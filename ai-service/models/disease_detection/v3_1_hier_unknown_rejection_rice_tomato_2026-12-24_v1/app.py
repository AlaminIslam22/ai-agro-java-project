import io,json,os
import numpy as np
from fastapi import FastAPI,UploadFile,File,HTTPException
from PIL import Image
import tensorflow as tf
BASE=os.path.dirname(os.path.abspath(__file__))
META=json.load(open(os.path.join(BASE,'metadata.json')))
TH=float(META['threshold']); RICE=META['classes']['rice']; TOM=META['classes']['tomato']; MAPPING=META['tflite']['output_mapping']
DISCLAIMER=META['disclaimer']
interp=tf.lite.Interpreter(model_path=os.path.join(BASE,'model_float32.tflite')); interp.allocate_tensors()
ii=interp.get_input_details()[0]; oo=interp.get_output_details()
app=FastAPI(title='AgroAI Rice/Tomato Disease API v3.1')
@app.get('/health')
def health(): return {'status':'ok','model':META['model'],'version':'v3.1','gate_classes':['known','unknown'],'crop_classes':['Rice','Tomato','Unknown'],'threshold':TH,'preprocessing':META['preprocessing']}
def softmax(z):
 return z if abs(z.sum()-1)<1e-3 and (z>=0).all() else np.exp(z-z.max())/np.exp(z-z.max()).sum()
@app.post('/predict')
async def predict(file:UploadFile=File(...)):
 data=await file.read()
 if not data: raise HTTPException(400,'empty file')
 try: im=Image.open(io.BytesIO(data)).convert('RGB').resize((224,224))
 except Exception: raise HTTPException(400,'invalid image file')
 arr=np.asarray(im,dtype=np.float32)[None]  # RGB 224x224 float32 0-255, no /255
 interp.set_tensor(ii['index'],arr); interp.invoke(); probs={}
 for k in ['gate','crop','rice','tomato']:
  jj=[j for j,o in enumerate(oo) if o['name']==MAPPING[k]][0]; probs[k]=softmax(interp.get_tensor(oo[jj]['index'])[0])
 score=float(probs['gate'][1]); pc=int(probs['crop'][:2].argmax()); head='rice' if pc==0 else 'tomato'; classes=RICE if pc==0 else TOM
 order=np.argsort(-probs[head])[:3]; top3=[{'disease':classes[int(i)],'confidence':float(probs[head][i])} for i in order]
 rejected=bool(score>=TH)
 return {'crop':['Rice','Tomato'][pc],'crop_confidence':float(probs['crop'][pc]),'disease':None if rejected else top3[0]['disease'],'confidence':None if rejected else top3[0]['confidence'],'top3':top3,'gate_unknown_prob':score,'threshold':TH,'rejected':rejected,'message':'Unsupported/non-leaf/unknown image; please upload a clear Rice or Tomato leaf photo.' if rejected else 'Accepted as supported Rice/Tomato leaf.','disclaimer':DISCLAIMER}
