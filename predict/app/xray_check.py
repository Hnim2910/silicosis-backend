"""Từ chối ảnh hoàn toàn không phải phim X-quang phổi, ngay sau bước tách phổi (PSPNet) của mô hình PG.

Dùng lại đúng các bước 1–3 của ml/pg/xu_ly_anh.py (ảnh xám, pad vuông, 512 INTER_AREA, PSPNet trên ảnh và ảnh đảo, chọn
chiều "chắc" hơn 1,5 lần, phổi = thành phần lớn nhất có xác suất > 0,5) nên không làm đổi kết quả chẩn đoán; PG.predict
nhớ kết quả PSPNet để mô hình không phải tách phổi lại.

Chỉ chặn khi KHÔNG thấy rõ lá phổi nào: phổi nhỏ, lệch, một bên mờ hay mất đều là đặc điểm của bệnh nhân và vẫn được
chẩn đoán. Phim bị xoay ngang được nhận (kèm cảnh báo) nếu xoay lại thì thấy phổi.

Hai bước, rẻ trước đắt sau:
  1. Màu (vài mili giây, trước cả khi chờ lượt khác): phim X-quang là ảnh xám. Ảnh có hơn COLOUR_FRAC điểm ảnh mang màu rõ
     (chênh kênh màu > COLOUR_DELTA) là ảnh chụp / giao diện, bị loại ngay, không cần tách phổi. 400 phim thật của bộ dữ
     liệu đồ án đều có độ màu 0 (kể cả phim lưu dạng RGB); 15/31 ảnh mẫu có màu và 6/6 ảnh giả giao diện bị loại ở bước này.
     Ngưỡng thấp (5%) vì ảnh nền trắng có vài khối màu (áp phích, ảnh chụp màn hình) chỉ có khoảng 20% điểm ảnh mang màu.
     Đánh đổi: phim chụp lại bằng điện thoại ám màu, hay có chú thích màu chiếm > 5% ảnh cũng bị loại; hãy dùng ảnh xám.
  2. Có phổi không (các bước dưới đây), chỉ với ảnh xám.

Tốc độ bước 2: mỗi lượt tách phổi (PSPNet) mất vài giây trên CPU, nên ảnh bị loại phải rẻ. Lượt đầu chạy 2 lần tách phổi (ảnh và
ảnh đảo, dùng chung với mô hình nên phim thật không tốn thêm). Chỉ khi lượt đầu "thấy gì đó giống phổi" (xác suất cao nhất
>= ROTATION_GATE) và còn trong ngân sách thời gian (RETRY_BUDGET_S) mới thử xoay 90°/270°, mỗi hướng 1 lần tách phổi, không
thử âm bản. Đo trên 50 phim xoay và 87 ảnh khác: mọi phim xoay đều qua cổng, 82% ảnh khác bị loại ngay sau 2 lần tách phổi.

Ngưỡng đo ngày 01/12/2026 bằng bộ công cụ đo riêng, không đưa vào repo (400 phim thật của bộ dữ liệu đồ án + 400 biến thể: ám màu,
âm bản, thu nhỏ, nén mạnh, cắt mép, có viền; 87 ảnh không phải X-quang: ảnh chụp, ảnh xám, chữ, nhiễu, giao diện):
  - phim thật: mỗi lá phổi chiếm >= 5,3% ảnh, độ chắc trung bình trong phổi >= 0,77;
  - ảnh khác: lá phổi "thấy được" lớn nhất có độ chắc <= 0,69 (lá còn lại <= 0,68% ảnh).
Với MIN_FRAC = 0,02 và MIN_CONF = 0,72: chặn 87/87 ảnh không phải X-quang, chặn nhầm 0/750 phim thật và biến thể.
Số liệu trên áp dụng cho bước 2 (phổi). Bước 1 (màu) là luật riêng, xem đánh đổi ở trên.
"""
from __future__ import annotations

import hashlib
import logging
import time
from typing import Callable, NamedTuple

import cv2
import numpy as np
import torch
from PIL import Image
from scipy import ndimage

from .errors import PredictError

S = 512
MIN_FRAC = 0.02
MIN_CONF = 0.72
ROTATED_WARNING = "Ảnh có vẻ bị xoay ngang; nên dùng phim đặt đúng chiều để kết quả chính xác hơn."
NOT_CHEST_XRAY_MESSAGE = ("Ảnh không phải phim X-quang phổi hợp lệ. Vui lòng chọn phim X-quang ngực thẳng "
                          "rồi chẩn đoán lại.")

Segment = Callable[[np.ndarray], tuple[np.ndarray, np.ndarray]]

log = logging.getLogger("predict")

# Xác suất lá phổi cao nhất ở lượt đầu tối thiểu để đáng thử xoay (mọi phim xoay đo được đều >= 0,33; 82% ảnh không phải
# X-quang < 0,3).
ROTATION_GATE = 0.3
# Bước màu: điểm ảnh "mang màu" khi chênh lệch giữa kênh lớn nhất và nhỏ nhất > COLOUR_DELTA; ảnh có màu khi quá COLOUR_FRAC
# điểm ảnh như vậy (đo trên ảnh thu nhỏ 128x128, cùng công thức với công cụ đo ngưỡng).
COLOUR_DELTA = 30
COLOUR_FRAC = 0.05
# Lượt đầu đã mất quá số giây này (máy chậm, tách phổi lâu) thì bỏ qua việc thử xoay để không vượt giới hạn chờ của backend.
RETRY_BUDGET_S = 15.0


def not_chest_xray() -> PredictError:
    return PredictError(400, "NOT_CHEST_XRAY", NOT_CHEST_XRAY_MESSAGE)


def _largest_cc(m: np.ndarray) -> np.ndarray:
    lab, n = ndimage.label(m)
    if n == 0:
        return m
    sz = ndimage.sum(m, lab, range(1, n + 1))
    return lab == (1 + int(np.argmax(sz)))


def lung_found(prob: np.ndarray, real_area: int) -> bool:
    """Một lá phổi thấy rõ: thành phần lớn nhất (xác suất > 0,5) chiếm >= MIN_FRAC ảnh và độ chắc trung bình >= MIN_CONF."""
    mask = _largest_cc(prob > 0.5)
    if not mask.any():
        return False
    return mask.sum() / max(real_area, 1) >= MIN_FRAC and float(prob[mask].mean()) >= MIN_CONF


class Look(NamedTuple):
    found: bool  # có ít nhất một lá phổi thấy rõ
    peak: float  # xác suất lá phổi cao nhất ở hướng đã chọn (0 nếu không có gì)


def colour_fraction(img: Image.Image) -> float:
    """Tỉ lệ điểm ảnh mang màu rõ (0 với ảnh xám / 16-bit / 1-bit)."""
    if img.mode in ("L", "LA", "1", "I", "I;16", "I;16L", "I;16B", "F"):
        return 0.0
    rgb = np.asarray(img.convert("RGB").resize((128, 128)), dtype=np.int16)
    return float(((rgb.max(2) - rgb.min(2)) > COLOUR_DELTA).mean())


def reject_colour(img: Image.Image) -> None:
    """Ảnh có màu thì không phải phim X-quang: PredictError 400 NOT_CHEST_XRAY, trước mọi bước tốn kém."""
    fraction = colour_fraction(img)
    if fraction > COLOUR_FRAC:
        log.info("xray check: colour image rejected (%.0f%% coloured pixels)", fraction * 100)
        raise not_chest_xray()


def look(gray: np.ndarray, segment: Segment, try_inverted: bool = True) -> Look:
    """Nhìn ảnh xám uint8 (như xu_ly_anh.doc_anh_xam). `try_inverted=False` bỏ lượt tách phổi trên ảnh đảo (nhanh gấp đôi)."""
    h, w = gray.shape
    n = max(h, w)
    oy, ox = (n - h) // 2, (n - w) // 2
    padded = np.zeros((n, n), np.uint8)
    padded[oy:oy + h, ox:ox + w] = gray
    p512 = cv2.resize(padded, (S, S), interpolation=cv2.INTER_AREA)
    pr, pl = segment(p512)
    if try_inverted:
        qr, ql = segment(255 - p512)

        def score(a, b):
            return float(a[a > 0.5].sum() + b[b > 0.5].sum())

        if score(qr, ql) >= 1.5 * max(score(pr, pl), 1.0):  # âm bản: mô hình tự đảo lại, ở đây cũng vậy
            pr, pl = qr, ql
    k = S / n
    real_area = (int(np.ceil((oy + h) * k)) - int(oy * k)) * (int(np.ceil((ox + w) * k)) - int(ox * k))
    return Look(lung_found(pr, real_area) or lung_found(pl, real_area), float(max(pr.max(), pl.max())))


def has_lungs(gray: np.ndarray, segment: Segment) -> bool:
    return look(gray, segment).found


def check(gray: np.ndarray, segment: Segment, clock: Callable[[], float] = time.monotonic) -> list[str]:
    """Không thấy phổi -> PredictError 400 NOT_CHEST_XRAY. Phim xoay ngang vẫn qua, trả câu cảnh báo cần thêm."""
    started = clock()
    first = look(gray, segment)
    if first.found:
        return []
    if first.peak >= ROTATION_GATE and clock() - started < RETRY_BUDGET_S:
        for turns in (1, 3):
            if look(np.ascontiguousarray(np.rot90(gray, turns)), segment, try_inverted=False).found:
                return [ROTATED_WARNING]
    log.info("xray check: not a chest X-ray (peak %.2f) after %.1f s, %s PSPNet runs", first.peak, clock() - started,
             getattr(segment, "runs", "?"))
    raise not_chest_xray()


class SegmentCache:
    """Bọc XuLyAnh._segment trong một lượt chẩn đoán: cùng ảnh 512 thì trả lại kết quả PSPNet đã có (bước kiểm tra và
    bước xử lý ảnh của mô hình dùng chung một lần tách phổi). `runs` = số lần PSPNet thật sự chạy."""

    def __init__(self, segment: Segment):
        self._segment = segment
        self._memo: dict[bytes, tuple[np.ndarray, np.ndarray]] = {}
        self.runs = 0

    def __call__(self, img512: np.ndarray):
        key = hashlib.sha1(np.ascontiguousarray(img512).tobytes()).digest()
        if key not in self._memo:
            # XuLyAnh._segment không tự tắt gradient (chỉ XuLyAnh.__call__ có @torch.no_grad); ở đây gọi trước
            # __call__ nên phải tự bọc, nếu không .numpy() báo "requires grad".
            with torch.no_grad():
                self._memo[key] = self._segment(img512)
            self.runs += 1
        return self._memo[key]
