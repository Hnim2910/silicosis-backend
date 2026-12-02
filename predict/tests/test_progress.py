"""Tiến độ thật của lượt chẩn đoán (app/progress.py, GET /progress/{id}, móc trong PG.predict). Không cần trọng số:
PG và XuLyAnh được thay bằng đối tượng giả cùng giao diện; không có dữ liệu bệnh nhân."""
import threading

import numpy as np
import torch

from app import progress
from app.pg import PG


def test_request_id_validation():
    assert progress.valid_request_id("3f2b9c1e-aaaa-4bbb-8ccc-0123456789ab")
    for bad in (None, "", "short", "has space in it 1234", "x" * 65, "../../etc/passwd-1234"):
        assert progress.valid_request_id(bad) is None


def test_stage_only_moves_forward():
    t = progress.Tracker()
    for stage in ("received", "check", "ocr", "ocr", "check", "features", "scoring"):
        t.set(stage)
    assert [s for s, _ in t.marks] == ["received", "check", "ocr", "features", "scoring"]
    assert t.stage == "scoring"
    assert set(t.durations()) == {"received", "check", "ocr", "features", "scoring"}


def test_store_returns_stage_and_prunes_old_entries(monkeypatch):
    store = progress.ProgressStore()
    t = store.start("req-12345678")
    assert store.stage("req-12345678") is None
    t.set("check")
    assert store.stage("req-12345678") == "check"
    assert store.stage("nobody-12345678") is None
    monkeypatch.setattr(progress, "MAX_ENTRIES", 3)
    for i in range(5):
        store.start(f"req-0000000{i}")
    assert len(store._items) <= 3 and store.stage("req-12345678") is None


def test_endpoint_reports_the_stage(client_no_model):
    r = client_no_model.get("/progress/unknown-12345678")
    assert r.status_code == 200 and r.json() == {"stage": None}
    assert client_no_model.get("/progress/bad id").json() == {"stage": None}


class FakeXuLyAnh:
    """Cùng thứ tự gọi như XuLyAnh.__call__: tách phổi, dò chữ, rồi BioViL-T."""

    def __init__(self):
        self.enc = torch.nn.Identity()

    def _segment(self, img):
        return np.zeros((2, 2)), np.zeros((2, 2))

    def _text_boxes(self, img, lung):
        return None, 0

    def __call__(self, anh):
        self._segment(np.zeros((4, 4)))
        self._text_boxes(None, None)
        self._text_boxes(None, None)  # nhiều hộp chữ: gọi lặp, bước vẫn chỉ ghi một lần
        self.enc(torch.zeros(1))
        return {"regf": None}


class FakeMh:
    def __init__(self, real):
        self._xu_ly_anh = real

    def du_doan(self, lam_sang, anh=None):
        return dict(nhan=1, xac_suat=0.5, xac_suat_theo_fold=[0.5], co_anh=anh is not None, nhom="x", nguong=0.1,
                    bao_nguy_co=True, chu_y_vung=None, qa_anh=None, canh_bao=[], disclaimer="x", experimental=True,
                    mo_hinh="x")


def fake_pg(real):
    pg = PG.__new__(PG)
    pg.mh = FakeMh(real)
    pg.check_xray = False
    pg.nguong = {"khong_phim": 0.0631}
    pg.model_version = "v"
    pg._lock = threading.Lock()
    pg._ensure_image = lambda: None
    return pg


def test_predict_reports_each_step_in_order_and_restores_the_model():
    real = FakeXuLyAnh()
    pg = fake_pg(real)
    seen = []
    pg.predict({}, anh=object(), progress=seen.append)
    steps = []
    for s in seen:
        if not steps or steps[-1] != s:
            steps.append(s)
    assert steps == ["check", "ocr", "features", "scoring"]
    assert "_segment" not in vars(real) and "_text_boxes" not in vars(real)
    assert not real.enc._forward_pre_hooks
    assert pg.mh._xu_ly_anh is real


def test_predict_without_image_reports_scoring_only():
    seen = []
    fake_pg(FakeXuLyAnh()).predict({}, progress=seen.append)
    assert seen == ["scoring"]
