"""Nạp mô hình PG (ml/pg, chép nguyên PAG/xuat_app_pg) và kiểm tra đầu vào lâm sàng cho PG.

Không sửa file trong gói: MoHinhPG tự kiểm sha256 các file trọng số theo <pg_weights>/cau_hinh_chung.json.
Bản PG-noctx: không dùng tỉnh (`tinh` gửi lên bị bỏ qua kèm cảnh báo) và có ngưỡng riêng cho nhóm có phim / không phim
(cau_hinh_chung.json -> "nguong"). Service từ chối nạp gói thiếu ngưỡng hoặc còn dùng tỉnh.
Danh sách cột, kiểu và mức nhận ra đọc thẳng từ fold*/ma_hoa_lam_sang.json (hợp 5 fold).

du_doan_pg.py làm `sys.path.insert(0, DIR)` rồi `from nghe import ...` (tên module chung chung). PG được nạp trong một
"phòng kín": tạm gỡ các khoá nghe / mo_hinh_pg / xu_ly_anh khỏi sys.modules, nạp, rồi trả sys.modules và sys.path về
như cũ, để không đụng module trùng tên nào khác trong tiến trình. Module PG giữ tham chiếu riêng tới hàm của nó.
"""
from __future__ import annotations

import hashlib
import importlib.util
import math
import sys
import threading
from collections.abc import Callable
from pathlib import Path

from PIL import Image

from . import xray_check

PREDICT_DIR = Path(__file__).resolve().parents[1]
MAX_TEXT = 500
MODEL_NAME = "PG ketqua (noctx): Graph Transformer 6 vùng ảnh + 6 nhóm lâm sàng, không dùng tỉnh, ngưỡng theo nhóm phim"
WEIGHTS = "mo_hinh_PG_noctx_web"
NHOM = ("co_phim", "khong_phim")
JOB_COLS = ("cviec", "pxuong", "cviec1", "cviec2")  # chữ nghề tự do -> mô hình tự tính *_lv
_ISOLATE = ("nghe", "mo_hinh_pg", "xu_ly_anh")


def resolve_dir(p: str) -> Path:
    """Đường dẫn tương đối tính từ thư mục predict/."""
    d = Path(p)
    return d if d.is_absolute() else PREDICT_DIR / d


def _load_isolated(pkg: Path):
    """Nạp du_doan_pg.py và xu_ly_anh.py của gói PG mà không để lại 'nghe'/'mo_hinh_pg'/'xu_ly_anh' trong sys.modules."""
    saved = {k: sys.modules.pop(k) for k in _ISOLATE if k in sys.modules}
    path_before = list(sys.path)
    try:
        spec = importlib.util.spec_from_file_location("pg_du_doan", pkg / "du_doan_pg.py")
        mod = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(mod)
        # du_doan_pg nạp xu_ly_anh "lười" bằng tên chung; nạp sẵn ở đây (trong phòng kín) để giữ đúng bản của gói.
        spec2 = importlib.util.spec_from_file_location("pg_xu_ly_anh", pkg / "xu_ly_anh.py")
        xla = importlib.util.module_from_spec(spec2)
        spec2.loader.exec_module(xla)
    finally:
        for k in _ISOLATE:
            sys.modules.pop(k, None)
        sys.modules.update(saved)
        sys.path[:] = path_before
    return mod, xla


def _match(v, allowed: set[str]) -> bool:
    """Giống du_doan_pg._muc: số 1 / "1" / "1.0" đều khớp mức "1"."""
    cand = [str(v)]
    if isinstance(v, (int, float)) and not isinstance(v, bool):
        f = float(v)
        cand += [str(f)] + ([str(int(f))] if f.is_integer() else [])
    return any(c in allowed for c in cand)


class PGSchema:
    """Kiểu từng cột: 'so' | 'chu' (chỉ học có ghi / bỏ trống, hoặc chữ nghề) | 'muc' (kèm các mức nhận ra)."""

    def __init__(self, folds: list[dict]):
        self.kind: dict[str, str] = {}
        self.levels: dict[str, list[str]] = {}
        self.derived = derived = {"bmi", "fev1_fvc"} | {c + "_lv" for c in JOB_COLS}  # mô hình tự tính, ghi đè
        for col in folds[0]["spec"]:
            if col in derived or col == "tinh":
                continue
            specs = [f["spec"][col] for f in folds]
            if specs[0][0] == "num":
                self.kind[col] = "so"
                continue
            lv: list[str] = []
            for s in specs:  # hợp các mức qua 5 fold, giữ thứ tự gặp
                lv += [x for x in s[1] if not x.startswith("__") and x not in lv]
            if lv:
                self.kind[col], self.levels[col] = "muc", lv
            else:
                self.kind[col] = "chu"
        for col in JOB_COLS:
            self.kind[col] = "chu"
        self._sets = {c: set(v) for c, v in self.levels.items()}

    def clean(self, raw: dict) -> tuple[dict, list[dict], list[dict]]:
        """Trả (dict sạch cho du_doan, lỗi chặn -> 422, cảnh báo không chặn). Không đưa giá trị người dùng vào lỗi."""
        out, errs, warns = {}, [], []
        for col, v in raw.items():
            if col == "tinh":  # bản noctx không dùng tỉnh
                warns.append({"field": col, "error": "UNKNOWN_FIELD_IGNORED"})
                continue
            if col in self.derived:
                warns.append({"field": col, "error": "DERIVED_FIELD_IGNORED"})
                continue
            kind = self.kind.get(col)
            if kind is None:
                warns.append({"field": col, "error": "UNKNOWN_FIELD_IGNORED"})
                continue
            if isinstance(v, str):
                v = v.strip()
            if v is None or v == "":
                continue  # bỏ trống
            if isinstance(v, (dict, list, bool)):
                errs.append({"field": col, "error": "INVALID_TYPE"})
                continue
            if kind == "so":
                try:
                    f = float(v.replace(",", ".")) if isinstance(v, str) else float(v)
                except ValueError:
                    f = math.nan
                if not math.isfinite(f):
                    errs.append({"field": col, "error": "NOT_A_NUMBER"})
                    continue
                out[col] = f
                continue
            if isinstance(v, str) and len(v) > MAX_TEXT:
                errs.append({"field": col, "error": "TOO_LONG", "max_length": MAX_TEXT})
                continue
            if kind == "muc" and not _match(v, self._sets[col]):
                # Mô hình coi là "có ghi nhưng không nhận ra" (không lỗi) -> vẫn gửi, kèm cảnh báo cho người nhập.
                warns.append({"field": col, "error": "UNRECOGNIZED_VALUE", "allowed": self.levels[col]})
            out[col] = v
        return out, errs, warns


def check_noctx(mh) -> dict[str, float]:
    """Gói phải là PG-noctx (không dùng tỉnh) và có ngưỡng trong (0, 1) cho cả hai nhóm; trả {nhom: nguong}."""
    if mh.dung_tinh:
        raise ValueError("gói PG còn dùng tỉnh; web chỉ nhận bản PG-noctx")
    ng = mh.nguong or {}
    out = {}
    for n in NHOM:
        try:
            v = float((ng.get(n) or {}).get("nguong"))
        except (TypeError, ValueError):
            v = math.nan
        if not 0 < v < 1:
            raise ValueError(f"gói PG thiếu ngưỡng hợp lệ cho nhóm {n}")
        out[n] = v
    return out


class PG:
    def __init__(self, pg_dir: str, biovil_path: str, device: str = "auto", weights: str = WEIGHTS,
                 check_xray: bool = True):
        self.dir = resolve_dir(pg_dir)
        cfg_path = self.dir / weights / "cau_hinh_chung.json"
        self.model_version = hashlib.sha256(cfg_path.read_bytes()).hexdigest()[:12]
        self.mod, self._xla = _load_isolated(self.dir)  # self.mod: module du_doan_pg riêng của PG
        mod = self.mod
        self.disclaimer = mod.DISCLAIMER
        self.mh = mod.MoHinhPG(self.dir / weights, thiet_bi=None if device == "auto" else device, kiem_tra_sha=True)
        self.nguong = check_noctx(self.mh)
        self.schema = PGSchema(self.mh.folds)
        self.biovil = resolve_dir(biovil_path)
        self.check_xray = check_xray  # từ chối ảnh không phải phim X-quang phổi (app/xray_check.py)
        self._lock = threading.Lock()

    @property
    def device(self) -> str:
        return str(self.mh.dev)

    @property
    def image_loaded(self) -> bool:
        return self.mh._xu_ly_anh is not None

    def _ensure_image(self):
        if self.mh._xu_ly_anh is None:
            if not self.biovil.is_file():
                raise FileNotFoundError("thiếu file BioViL-T")
            # Cùng lời gọi như MoHinhPG.xu_ly_anh(), nhưng dùng bản xu_ly_anh nạp trong phòng kín.
            self.mh._xu_ly_anh = self._xla.XuLyAnh(str(self.biovil), thiet_bi=str(self.mh.dev))

    def load_image_model(self):
        with self._lock:
            self._ensure_image()

    def predict(self, lam_sang: dict, anh: Image.Image | None = None, warns: list[dict] | None = None,
                progress: Callable[[str], None] | None = None) -> dict:
        """Kèm ảnh: ngoài điểm ghép còn trả
        - xac_suat_lam_sang: cùng mô hình chạy không kèm ảnh (đúng như một lượt chỉ lâm sàng), so với nguong_lam_sang;
        - xac_suat_anh: THỬ NGHIỆM, cùng mô hình chạy với ảnh và bỏ trống toàn bộ lâm sàng. Mô hình chưa học kiểu đầu vào
          này, không có ngưỡng, chưa được kiểm chứng.
        Ảnh chỉ xử lý một lần (OCR + tách phổi mất ~12 giây); hai điểm phụ dùng lại đặc trưng ảnh, thêm ~0,2 giây.
        Trước đó ảnh được kiểm tra có phải phim X-quang phổi không (xray_check, dùng chung kết quả tách phổi với mô
        hình); không phải -> PredictError 400 NOT_CHEST_XRAY.
        `progress(tên_bước)` được gọi khi bắt đầu từng bước: check, ocr, features, scoring (app/progress.py)."""
        note = progress or (lambda _stage: None)
        xs_ls = xs_anh = None
        extra_warnings: list[str] = []
        if anh is not None and self.check_xray:
            note("check")
            xray_check.reject_colour(anh)  # ảnh màu: loại ngay, không chờ khoá, không tách phổi
        with self._lock:
            if anh is None:
                note("scoring")
                r = self.mh.du_doan(lam_sang)
            else:
                self._ensure_image()
                real = self.mh._xu_ly_anh
                cache = xray_check.SegmentCache(real._segment)
                real._segment = cache  # thuộc tính của instance che method của lớp, gỡ ra ở finally
                text_boxes = real._text_boxes

                def timed_text_boxes(*args, **kwargs):  # bước dò chữ trên phim
                    note("ocr")
                    return text_boxes(*args, **kwargs)

                real._text_boxes = timed_text_boxes
                # BioViL-T chạy khi bắt đầu trích đặc trưng; hook gỡ ở finally, không đụng gói ml/pg
                hook = real.enc.register_forward_pre_hook(lambda *_: note("features"))
                try:
                    note("check")
                    if self.check_xray:
                        extra_warnings = xray_check.check(self._xla.doc_anh_xam(anh), cache)
                    feats = real(anh)
                finally:
                    hook.remove()
                    del real._segment
                    del real._text_boxes
                note("scoring")
                self.mh._xu_ly_anh = lambda _anh: feats  # du_doan gọi lại bước xử lý ảnh: trả kết quả đã có
                try:
                    r = self.mh.du_doan(lam_sang, anh=anh)
                    xs_anh = self.mh.du_doan({}, anh=anh)["xac_suat"]
                finally:
                    self.mh._xu_ly_anh = real
                xs_ls = self.mh.du_doan(lam_sang)["xac_suat"]
        return dict(
            nhan=r["nhan"], xac_suat=r["xac_suat"], xac_suat_theo_fold=r["xac_suat_theo_fold"], co_anh=r["co_anh"],
            nhom=r["nhom"], nguong=r["nguong"], bao_nguy_co=r["bao_nguy_co"],
            xac_suat_lam_sang=xs_ls, nguong_lam_sang=self.nguong["khong_phim"] if xs_ls is not None else None,
            xac_suat_anh=xs_anh,
            chu_y_vung=r["chu_y_vung"], qa_anh=r["qa_anh"], canh_bao=[*r["canh_bao"], *extra_warnings],
            canh_bao_dau_vao=warns or [], disclaimer=r["disclaimer"], experimental=r["experimental"],
            mo_hinh=r["mo_hinh"], model_name=MODEL_NAME, model_version=self.model_version)
