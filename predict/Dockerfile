# Service AI (FastAPI, mô hình PG) chạy bằng CPU. Build trong thư mục predict/: docker build -t silicocare-predict .
# Trọng số mô hình nằm trong image:
#   ml/pg/mo_hinh_PG_noctx_web/   (trọng số PG, ~28 MB, có sẵn trong repo, chép vào bằng COPY ml/pg)
#   ml/pg/biovil_t_image_model_proj_size_128.pt   (BioViL-T, ~105 MB, tải từ Hugging Face lúc build, có kiểm sha256)
#   PSPNet tách phổi (~273 MB): torchxrayvision tải lúc build
# Nhờ vậy sau khi build, container chạy được mà không cần Internet.
FROM python:3.13-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1

# OpenCV cần libGL / glib
RUN apt-get update \
    && apt-get install -y --no-install-recommends libgl1 libglib2.0-0 \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
RUN pip install torch==2.6.0 torchvision==0.21.0 --index-url https://download.pytorch.org/whl/cpu
COPY requirements-docker.txt .
RUN pip install -r requirements-docker.txt

RUN groupadd --system app && useradd --system --gid app --create-home --home-dir /home/app app
USER app
# Trọng số PSPNet (tách phổi, ~273 MB) do torchxrayvision tải lần đầu: tải sẵn lúc build để chạy không cần Internet.
RUN python -c "import torchxrayvision as xrv; xrv.baseline_models.chestx_det.PSPNet()"

COPY --chown=app:app app ./app
COPY --chown=app:app ml/pg ./ml/pg
COPY --chown=app:app scripts ./scripts
RUN python scripts/download_biovil.py

EXPOSE 8001
HEALTHCHECK --interval=30s --timeout=5s --start-period=180s --retries=3 \
    CMD python -c "import json,urllib.request; d=json.load(urllib.request.urlopen('http://127.0.0.1:8001/health', timeout=4)); exit(0 if d.get('model_loaded') else 1)"
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8001"]
