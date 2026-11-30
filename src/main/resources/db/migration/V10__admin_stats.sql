-- Số liệu cho trang Tổng quan của quản trị viên (chỉ hiệu năng hệ thống và tài khoản, không dữ liệu y tế).
-- users.last_login_at: lần đăng nhập thành công gần nhất (đăng ký xong cũng tính là đăng nhập).
-- predictions.duration_ms: thời gian từ lúc gọi mô hình tới lúc có kết quả hoặc hết giờ chờ, tính bằng mili giây.
-- Dữ liệu cũ để trống hai cột; thống kê chỉ tính các dòng có giá trị.

ALTER TABLE users ADD COLUMN last_login_at TIMESTAMPTZ;

ALTER TABLE predictions ADD COLUMN duration_ms INTEGER CHECK (duration_ms >= 0);

CREATE INDEX ix_predictions_created_at ON predictions (created_at) WHERE deleted_at IS NULL;
CREATE INDEX ix_refresh_tokens_created_at ON refresh_tokens (created_at);
