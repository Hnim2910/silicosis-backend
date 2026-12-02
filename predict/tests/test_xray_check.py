"""Nhận diện ảnh không phải phim X-quang phổi (app/xray_check.py). Phần luật dùng PSPNet giả, không cần trọng số;
bài cuối chạy service thật (cần trọng số PG + BioViL-T). Chỉ dùng ảnh tổng hợp, không có dữ liệu bệnh nhân."""
import io

import numpy as np
import pytest
from PIL import Image

from app import xray_check
from app.errors import PredictError
from conftest import fake_xray

S = xray_check.S


def lungs(conf_r=0.95, conf_l=0.95, size_r=0.1, size_l=0.1):
    """Hai bản đồ xác suất 512x512: hai hình chữ nhật ở hai bên, chiếm size_* diện tích, xác suất conf_*."""
    pr, pl = np.zeros((S, S), np.float32), np.zeros((S, S), np.float32)
    for prob, conf, size, x0 in ((pr, conf_r, size_r, 60), (pl, conf_l, size_l, 290)):
        if size > 0:
            h = 300
            w = max(1, int(size * S * S / h))
            prob[100:100 + h, x0:x0 + w] = conf
    return pr, pl


def fixed(pr, pl):
    """PSPNet giả: ảnh gốc ra (pr, pl), ảnh đảo không thấy gì."""
    empty = np.zeros((S, S), np.float32)
    return lambda img: (pr, pl) if img.mean() < 128 else (empty, empty)


GRAY = np.full((S, S), 40, np.uint8)  # ảnh tối: PSPNet giả coi là ảnh gốc


def test_two_clear_lungs_pass():
    assert xray_check.check(GRAY, fixed(*lungs())) == []


@pytest.mark.parametrize("pair", [lungs(size_l=0), lungs(conf_l=0.3), lungs(size_r=0.03, size_l=0.002)])
def test_one_clear_lung_is_enough(pair):
    """Một bên mờ, mất hoặc rất nhỏ là đặc điểm bệnh nhân: vẫn chẩn đoán."""
    assert xray_check.check(GRAY, fixed(*pair)) == []


@pytest.mark.parametrize("pair", [lungs(0, 0, 0, 0), lungs(conf_r=0.69, conf_l=0.59, size_r=0.084, size_l=0.0068),
                                  lungs(size_r=0.01, size_l=0.01)])
def test_no_clear_lung_is_rejected(pair):
    """Không thấy gì; ca khó nhất của bộ đo (phổi to nhưng độ chắc 0,69); phổi quá nhỏ (1% ảnh)."""
    with pytest.raises(PredictError) as e:
        xray_check.check(GRAY, fixed(*pair))
    assert (e.value.status, e.value.code) == (400, "NOT_CHEST_XRAY")


def test_inverted_film_is_read_like_the_model():
    """Âm bản: ảnh đảo "chắc" hơn 1,5 lần thì dùng ảnh đảo, như xu_ly_anh.py."""
    pr, pl = lungs()
    empty = np.zeros((S, S), np.float32)
    seg = lambda img: (pr, pl) if img.mean() >= 128 else (empty, empty)  # noqa: E731
    assert xray_check.check(GRAY, seg) == []


class Counting:
    """PSPNet giả đếm số lần chạy; `weak` = ảnh gốc chỉ cho một phản ứng yếu (đáng thử xoay nhưng chưa phải phổi)."""

    def __init__(self, upright_has_lungs=False, weak=0.5, rotated_has_lungs=True):
        self.calls = 0
        self.upright_has_lungs, self.weak, self.rotated_has_lungs = upright_has_lungs, weak, rotated_has_lungs

    def __call__(self, img):
        self.calls += 1
        empty = np.zeros((S, S), np.float32)
        if img.mean() >= 128:  # ảnh đảo: không thấy gì
            return empty, empty
        if img[:4].mean() > 200:  # ảnh đang đứng nguyên (ảnh test có hàng trên cùng sáng)
            if self.upright_has_lungs:
                return lungs()
            hint = np.zeros((S, S), np.float32)
            hint[0:5, 0:5] = self.weak
            return hint, empty
        return lungs() if self.rotated_has_lungs else (empty, empty)  # ảnh đã xoay


def top_bright():
    gray = np.full((S, S), 40, np.uint8)
    gray[:8, :] = 255
    return gray


def test_rotated_film_passes_with_a_warning():
    """Ảnh gốc chỉ có phản ứng yếu (đáng thử xoay); xoay 90° thì thấy phổi -> qua kèm cảnh báo."""
    seg = Counting()
    assert xray_check.check(top_bright(), seg) == [xray_check.ROTATED_WARNING]
    assert seg.calls == 3  # ảnh gốc + ảnh đảo + 1 lần xoay (lần xoay không thử âm bản)


def test_rotation_is_not_tried_when_nothing_looks_like_a_lung():
    """Ảnh không phải X-quang (phản ứng rất yếu): bị loại sau đúng 2 lần tách phổi, không thử xoay."""
    seg = Counting(weak=0.1, rotated_has_lungs=True)
    with pytest.raises(PredictError):
        xray_check.check(top_bright(), seg)
    assert seg.calls == 2


def test_rotation_costs_one_run_per_direction_and_no_inverted_pass():
    seg = Counting(rotated_has_lungs=False)
    with pytest.raises(PredictError):
        xray_check.check(top_bright(), seg)
    assert seg.calls == 4  # 2 (ảnh gốc, ảnh đảo) + 1 (xoay 90°) + 1 (xoay 270°), thay vì 6


def test_slow_first_pass_skips_rotation_to_stay_inside_the_timeout():
    ticks = iter([0.0, xray_check.RETRY_BUDGET_S + 1, xray_check.RETRY_BUDGET_S + 2, xray_check.RETRY_BUDGET_S + 3])
    seg = Counting()
    with pytest.raises(PredictError):
        xray_check.check(top_bright(), seg, clock=lambda: next(ticks))
    assert seg.calls == 2


def test_padding_is_not_counted_as_image_area():
    """Ảnh dẹt được pad vuông; diện tích phổi tính trên phần ảnh thật như xu_ly_anh.py."""
    wide = np.full((S // 4, S), 40, np.uint8)  # phần ảnh thật = 1/4 ảnh 512
    pr, pl = lungs(size_r=0.008, size_l=0)  # 0,8% của 512x512 = 3,2% của phần ảnh thật
    assert xray_check.check(wide, fixed(pr, pl)) == []


def test_segment_cache_runs_pspnet_once_per_image():
    calls = []

    def seg(img):
        calls.append(1)
        return lungs()

    cache = xray_check.SegmentCache(seg)
    img = np.zeros((S, S), np.uint8)
    cache(img)
    cache(img.copy())
    cache(255 - img)
    assert len(calls) == 2


def test_segment_cache_calls_pspnet_without_gradients():
    """Lỗi đã gặp: XuLyAnh._segment gọi ngoài __call__ (không có no_grad) làm .numpy() báo "requires grad"."""
    import torch

    seen = []

    def seg(img):
        seen.append(torch.is_grad_enabled())
        return lungs()

    xray_check.SegmentCache(seg)(np.zeros((S, S), np.uint8))
    assert seen == [False]


def photo(size=(300, 200)):
    """Ảnh giả kiểu ảnh chụp: nền xanh lá, ô đỏ (hơn 30% điểm ảnh mang màu)."""
    img = Image.new("RGB", size, (60, 160, 90))
    img.paste((200, 40, 40), (0, 0, size[0] // 2, size[1]))
    return img


@pytest.mark.parametrize("mode", ["L", "RGB", "RGBA", "P", "I;16"])
def test_grey_images_are_not_coloured_whatever_their_mode(mode):
    grey = Image.fromarray(np.tile(np.linspace(0, 255, 64, dtype=np.uint8), (64, 1)), mode="L")
    img = grey.convert(mode) if mode != "I;16" else Image.fromarray(np.arange(4096, dtype=np.uint16).reshape(64, 64))
    assert xray_check.colour_fraction(img) == 0.0
    xray_check.reject_colour(img)


def test_mild_tint_passes_strong_colour_is_rejected():
    base = np.tile(np.linspace(40, 200, 64, dtype=np.float32), (64, 1))
    mild = Image.fromarray(np.stack([base + 8, base, base - 8], axis=2).clip(0, 255).astype(np.uint8))
    xray_check.reject_colour(mild)  # chênh lệch kênh 16 < 30: không phải ảnh màu
    with pytest.raises(PredictError) as e:
        xray_check.reject_colour(photo())
    assert (e.value.status, e.value.code) == (400, "NOT_CHEST_XRAY")


def test_a_few_coloured_pixels_are_tolerated():
    """Dấu chữ / viền màu nhỏ trên phim (< 5% ảnh) không làm phim bị loại."""
    arr = np.full((100, 100, 3), 120, np.uint8)
    arr[:4, :] = (200, 30, 30)  # 4% ảnh
    xray_check.reject_colour(Image.fromarray(arr))


def test_poster_on_a_white_background_is_rejected():
    """Ca đã gặp: áp phích nền trắng, khoảng 20% điểm ảnh mang màu, từng lọt qua ngưỡng 30%."""
    arr = np.full((200, 300, 3), 250, np.uint8)  # nền trắng
    arr[10:30, 20:280] = (20, 40, 120)  # tiêu đề xanh đậm (khoảng 9% ảnh)
    arr[70:200, 20:140] = (225, 235, 250)  # cột xanh nhạt (chênh kênh < 30: không tính)
    arr[70:130, 150:280] = (255, 190, 140)  # khối cam nhạt (khoảng 13% ảnh)
    assert 0.05 < xray_check.colour_fraction(Image.fromarray(arr)) < 0.3
    with pytest.raises(PredictError):
        xray_check.reject_colour(Image.fromarray(arr))


def test_colour_image_is_rejected_before_any_segmentation():
    """PG.predict loại ảnh màu ngay (không chờ khoá, không gọi PSPNet) và báo bước check."""
    from test_progress import FakeXuLyAnh, fake_pg

    real = FakeXuLyAnh()
    seen = []
    real._segment = lambda img: pytest.fail("PSPNet không được chạy với ảnh màu")
    pg = fake_pg(real)
    pg.check_xray = True
    pg._lock.acquire()  # một lượt khác đang chạy: ảnh màu vẫn bị loại ngay
    try:
        with pytest.raises(PredictError) as e:
            pg.predict({}, anh=photo(), progress=seen.append)
    finally:
        pg._lock.release()
    assert e.value.code == "NOT_CHEST_XRAY" and seen == ["check"]


def test_service_rejects_a_non_xray_image(client_pg_xray_check):
    noise = Image.fromarray(np.random.default_rng(1).integers(0, 256, (400, 400), dtype=np.uint8))
    buf = io.BytesIO()
    noise.save(buf, format="PNG")
    r = client_pg_xray_check.post("/predict/pg", data={"lam_sang": "{}"},
                                  files={"file": ("x.png", buf.getvalue(), "image/png")})
    assert r.status_code == 400
    assert r.json()["code"] == "NOT_CHEST_XRAY"


def test_service_check_off_keeps_old_behaviour(client_pg_only):
    r = client_pg_only.post("/predict/pg", data={"lam_sang": "{}"},
                            files={"file": ("x.png", fake_xray(), "image/png")})
    assert r.status_code == 200
