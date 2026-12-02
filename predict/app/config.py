from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Cấu hình đọc từ biến môi trường hoặc predict/.env."""

    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore",
                                      protected_namespaces=())

    device: str = "auto"  # auto | cpu | cuda
    # Mô hình PG (chép nguyên PAG/xuat_app_pg). Trọng số trong <pg_dir>/<pg_weights> (không có trong git).
    pg_dir: str = "ml/pg"
    # Thư mục trọng số trong pg_dir. Bản PG-noctx: không dùng tỉnh, có ngưỡng theo nhóm có / không phim.
    pg_weights: str = "mo_hinh_PG_noctx_web"
    # File BioViL-T gốc (chỉ cần khi PG nhận ảnh). Tương đối tính từ predict/.
    biovil_path: str = "ml/pg/biovil_t_image_model_proj_size_128.pt"
    # true: nạp phần xử lý ảnh PG (PSPNet + BioViL-T + OCR) lúc khởi động; false: nạp ở lần gửi ảnh đầu tiên.
    preload_pg_image: bool = True
    # true: từ chối ảnh không phải phim X-quang phổi (400 NOT_CHEST_XRAY), xem app/xray_check.py.
    check_xray: bool = True
    max_upload_mb: int = 10
    max_image_pixels: int = 50_000_000
    max_clinical_kb: int = 64

    # Biến của model cũ / New Way (MODEL_PATH, THRESHOLD, NEW_WAY_DIR, PRELOAD_IMAGE_MODEL) đã bỏ;
    # extra="ignore" nên .env cũ còn các biến đó vẫn chạy.
