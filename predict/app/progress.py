"""Tiến độ thật của một lượt chẩn đoán, để web hiển thị đúng bước đang chạy.

Backend gửi kèm header `X-Request-Id`; `predict_pg` ghi lại bước hiện tại, `GET /progress/{id}` trả bước đó. Bộ nhớ trong
tiến trình (service chạy một bản, chỉ nghe 127.0.0.1), tự dọn theo thời gian. Không chứa dữ liệu bệnh nhân: chỉ tên bước.

Các bước (theo thứ tự): received (nhận và kiểm tra dữ liệu), check (nhận diện ảnh: tách phổi PSPNet), ocr (dò chữ và cắt
vùng phổi), features (đặc trưng ảnh BioViL-T), scoring (tính điểm). Lượt không ảnh chỉ có received và scoring.
"""
from __future__ import annotations

import logging
import re
import threading
import time

log = logging.getLogger("predict")

STAGES = ("received", "check", "ocr", "features", "scoring")
REQUEST_ID = re.compile(r"^[A-Za-z0-9-]{8,64}$")
TTL_SECONDS = 600
MAX_ENTRIES = 500


def valid_request_id(value: str | None) -> str | None:
    return value if value and REQUEST_ID.match(value) else None


class Tracker:
    """Bước hiện tại của một lượt và thời điểm bắt đầu mỗi bước (để ghi log thời gian từng bước)."""

    def __init__(self):
        self.stage: str | None = None
        self.marks: list[tuple[str, float]] = []
        self.created = time.monotonic()

    def set(self, stage: str):
        # Chỉ đi tới, không lùi: wrapper có thể bị gọi lại (OCR gọi nhiều lần).
        if self.stage is not None and STAGES.index(stage) <= STAGES.index(self.stage):
            return
        self.stage = stage
        self.marks.append((stage, time.monotonic()))

    def durations(self) -> dict[str, float]:
        """Giây của từng bước; bước cuối tính tới lúc gọi."""
        now = time.monotonic()
        out = {}
        for i, (stage, start) in enumerate(self.marks):
            end = self.marks[i + 1][1] if i + 1 < len(self.marks) else now
            out[stage] = round(end - start, 2)
        return out


class ProgressStore:
    def __init__(self):
        self._lock = threading.Lock()
        self._items: dict[str, Tracker] = {}

    def start(self, request_id: str | None) -> Tracker:
        """Theo dõi một lượt mới; không có (hoặc sai) request id thì vẫn trả Tracker để mã gọi chung một đường."""
        tracker = Tracker()
        if request_id:
            with self._lock:
                self._prune()
                self._items[request_id] = tracker
        return tracker

    def stage(self, request_id: str) -> str | None:
        with self._lock:
            tracker = self._items.get(request_id)
            return tracker.stage if tracker else None

    def _prune(self):
        now = time.monotonic()
        for key in [k for k, t in self._items.items() if now - t.created > TTL_SECONDS]:
            del self._items[key]
        while len(self._items) >= MAX_ENTRIES:  # dict giữ thứ tự thêm vào: bỏ cái cũ nhất
            del self._items[next(iter(self._items))]
