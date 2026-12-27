import io,json,os
import numpy as np
from fastapi import FastAPI,UploadFile,File,HTTPException
from PIL import Image
import tensorflow as tf
BASE=os.path.dirname(__file__)
CLASSES=json.load(open(os.path.join(BASE,"class_names.json")))
MODEL=tf.keras.models.load_model(os.path.join(BASE,os.environ.get("MODEL_FILE","model.keras")))
app=FastAPI(title="AgroAI Disease Detection")
@app.get("/health")
def health(): return {"status":"ok","classes":len(CLASSES),"model":"v2_4_26class_20261221_v2"}
@app.post("/predict")
async def predict(file:UploadFile=File(...)):
 data=await file.read()
 if len(data)>10*1024*1024: raise HTTPException(413,"file too large")
 try: img=Image.open(io.BytesIO(data)).convert("RGB").resize((224,224))
 except Exception: raise HTTPException(400,"invalid image")
 x=np.asarray(img,dtype=np.float32)[None]  # 0-255, do not divide by 255
 prob=MODEL.predict(x,verbose=0)[0]; order=np.argsort(prob)[::-1][:5]
 top=[{"class_name":CLASSES[i],"confidence":float(prob[i])} for i in order]
 best=top[0]["class_name"]; crop,label=(best.split("__",1)+[best])[:2] if "__" in best else ("Unknown",best)
 return {"crop":crop,"label":label,"class_name":best,"confidence":top[0]["confidence"],"top5":top}
