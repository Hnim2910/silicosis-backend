-- Lượt có phim: thêm điểm lâm sàng (cùng mô hình PG chạy không kèm ảnh, so với ngưỡng nhóm không phim) và điểm X-quang
-- THỬ NGHIỆM (cùng mô hình chạy với ảnh, bỏ trống lâm sàng; không có ngưỡng, chưa kiểm chứng).
-- Không xoá dữ liệu: lượt tạo trước bản này để trống ba cột.

ALTER TABLE predictions
    ADD COLUMN xac_suat_lam_sang DOUBLE PRECISION CHECK (xac_suat_lam_sang >= 0 AND xac_suat_lam_sang <= 1),
    ADD COLUMN nguong_lam_sang   DOUBLE PRECISION CHECK (nguong_lam_sang > 0 AND nguong_lam_sang < 1),
    ADD COLUMN xac_suat_anh      DOUBLE PRECISION CHECK (xac_suat_anh >= 0 AND xac_suat_anh <= 1);

-- Chỉ lượt SUCCESS có phim mới có các điểm này, và có thì có đủ cả ba.
ALTER TABLE predictions ADD CONSTRAINT predictions_diem_thanh_phan_check CHECK (
    (xac_suat_lam_sang IS NULL AND nguong_lam_sang IS NULL AND xac_suat_anh IS NULL)
    OR (status = 'SUCCESS' AND co_anh = TRUE
        AND xac_suat_lam_sang IS NOT NULL AND nguong_lam_sang IS NOT NULL AND xac_suat_anh IS NOT NULL));
