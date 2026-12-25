# DEC-104 拍照识药 OCR 运行时镜像（python:3.11 + RapidOCR / onnxruntime）
# 构建：docker build -t yaoanjian-ocr:1 deploy/ocr
# 宿主机 ./ocr 目录挂载到 /opt/ocr，执行：python /opt/ocr/ocr_image_prod.py <图片路径>
FROM python:3.11-slim-bookworm

RUN apt-get update -qq \
 && apt-get install -y --no-install-recommends libxcb1 libgl1 libglib2.0-0 \
 && rm -rf /var/lib/apt/lists/*

# 国内环境用清华镜像；仅安装推理所需，不装 torch
RUN pip install --no-cache-dir -i https://pypi.tuna.tsinghua.edu.cn/simple \
      --only-binary=:all: opencv-python-headless rapidocr_onnxruntime

CMD ["sleep", "infinity"]
