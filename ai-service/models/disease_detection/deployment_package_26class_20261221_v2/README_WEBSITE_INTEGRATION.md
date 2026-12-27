# v2_5_26class_gpu_finetune_20261221_v1

GPU fine-tune of v2_4 on Tesla T4, same 26-class manifest/split, validation-selected, no test tuning.

Validation acc 0.8091 macroF1 0.7898; Test acc 0.8063 macroF1 0.7931.
Tomato test acc 0.6538 macroF1 0.6345 (baseline 0.4923/0.3361).

Input RGB 224x224 float32 0-255, do NOT divide by 255.
Attribution: Mango Leaf Disease Dataset DOI 10.17632/7ghdbftp54.1 CC BY 4.0.

POST /predict multipart file; GET /health. Backend deploy pending GitHub/Render.