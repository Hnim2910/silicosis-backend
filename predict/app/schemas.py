from pydantic import BaseModel, ConfigDict

class HealthResponse(BaseModel):
    model_config = ConfigDict(protected_namespaces=())

    status: str
    model_loaded: bool
    image_model_loaded: bool
    device: str | None
    model_version: str | None
    model_name: str | None


class FieldError(BaseModel):
    field: str
    error: str
    allowed: list[str] | None = None
    max_length: int | None = None


class ErrorResponse(BaseModel):
    code: str
    message: str
    errors: list[FieldError] | None = None


class PGResult(BaseModel):
    """Kết quả POST /predict/pg (MoHinhPG.du_doan() + tên/phiên bản).
    `nguong` theo nhóm (`co_phim` / `khong_phim`); `bao_nguy_co` = xac_suat >= nguong ("Có nguy cơ")."""

    model_config = ConfigDict(protected_namespaces=())

    nhan: str
    xac_suat: float
    xac_suat_theo_fold: list[float]
    co_anh: bool
    nhom: str
    nguong: float
    bao_nguy_co: bool
    # Chỉ khi có ảnh: điểm của cùng mô hình chạy không kèm ảnh (ngưỡng = ngưỡng nhóm không phim) và điểm THỬ NGHIỆM
    # chỉ từ ảnh (bỏ trống lâm sàng; mô hình chưa học kiểu đầu vào này, không có ngưỡng).
    xac_suat_lam_sang: float | None = None
    nguong_lam_sang: float | None = None
    xac_suat_anh: float | None = None
    chu_y_vung: dict[str, float] | None = None
    qa_anh: dict | None = None
    canh_bao: list[str]
    canh_bao_dau_vao: list[FieldError]
    disclaimer: str
    experimental: bool
    mo_hinh: str
    model_name: str
    model_version: str

