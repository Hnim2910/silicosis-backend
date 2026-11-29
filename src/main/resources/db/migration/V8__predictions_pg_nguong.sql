-- Mô hình PG-noctx: bỏ tỉnh, thêm ngưỡng theo nhóm (có phim 0,1627 / không phim 0,0631) và nhãn
-- "Có nguy cơ" (bao_nguy_co = TRUE, xac_suat >= nguong) / "Nguy cơ thấp" (FALSE).
-- CẢNH BÁO: XOÁ mọi lượt chẩn đoán cũ (đã thống nhất chỉ là dữ liệu thử, không có ngưỡng/nhãn). Tệp ảnh cũ trên đĩa
-- không bị xoá tự động. Bảng refresh_tokens, password_reset_otp không đổi.

DELETE FROM predictions;

-- Tỉnh không còn là đầu vào: bỏ khỏi tiểu sử bệnh nhân.
UPDATE users SET tieu_su = tieu_su - 'tinh' WHERE tieu_su ? 'tinh';

ALTER TABLE predictions DROP CONSTRAINT predictions_result_check;

ALTER TABLE predictions
    -- Ngưỡng của nhóm (có phim / không phim) mô hình dùng cho lượt này
    ADD COLUMN nguong      DOUBLE PRECISION CHECK (nguong > 0 AND nguong < 1),
    -- TRUE = "Có nguy cơ", FALSE = "Nguy cơ thấp"
    ADD COLUMN bao_nguy_co BOOLEAN;

-- SUCCESS có xác suất, ngưỡng và nhãn khớp nhau; FAILED chỉ có mã lỗi
ALTER TABLE predictions ADD CONSTRAINT predictions_result_check CHECK (
    (status = 'SUCCESS' AND error_code IS NULL AND model_version IS NOT NULL
        AND xac_suat IS NOT NULL AND xac_suat_theo_fold IS NOT NULL AND canh_bao IS NOT NULL
        AND nguong IS NOT NULL AND bao_nguy_co IS NOT NULL AND bao_nguy_co = (xac_suat >= nguong)
        AND co_anh IS NOT NULL AND co_anh = (image_storage_key IS NOT NULL)
        AND (co_anh = TRUE OR chu_y_vung IS NULL))
    OR (status = 'FAILED' AND error_code IS NOT NULL AND xac_suat IS NULL AND xac_suat_theo_fold IS NULL
        AND chu_y_vung IS NULL AND canh_bao IS NULL AND nguong IS NULL AND bao_nguy_co IS NULL));
