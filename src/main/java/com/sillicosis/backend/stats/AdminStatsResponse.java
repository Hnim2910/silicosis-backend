package com.sillicosis.backend.stats;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Số liệu tổng hợp cho trang Tổng quan của quản trị viên: chỉ tài khoản và hiệu năng hệ thống. Không có điểm, nhãn,
 * dữ liệu lâm sàng hay ảnh; mọi số đều là số đếm hoặc thời gian.
 *
 * @param accounts tài khoản chưa xoá
 * @param predictions lượt chẩn đoán chưa xoá
 * @param duration thời gian chạy mô hình trong {@code windowDays} ngày (chỉ lượt có đo)
 * @param success lượt thành công / lỗi trong {@code windowDays} ngày
 * @param daily 7 ngày gần nhất theo giờ Việt Nam, cũ trước
 * @param hourly 24 khung giờ (0–23, giờ Việt Nam): trung bình mỗi ngày trong {@code windowDays} ngày
 */
public record AdminStatsResponse(Instant generatedAt, int windowDays, Accounts accounts, Predictions predictions,
		Duration duration, Success success, List<Day> daily, List<Hour> hourly) {

	/** {@code recent}: tạo trong {@code windowDays} ngày qua. */
	public record Accounts(long total, long recent) {
	}

	public record Predictions(long total, long recent) {
	}

	/** Mili giây; null khi chưa có lượt nào được đo. {@code withImage} / {@code withoutImage}: trung vị theo loại. */
	public record Duration(long measured, Long medianMs, Long p95Ms, Long medianWithImageMs,
			Long medianWithoutImageMs) {
	}

	public record Success(long total, long succeeded, long failed) {
	}

	public record Day(LocalDate date, long succeeded, long failed) {
	}

	/**
	 * {@code activeUsers}: số người khác nhau có đăng nhập / làm mới phiên trong khung giờ; {@code predictions}: số lượt
	 * chẩn đoán tạo trong khung giờ. Cả hai là trung bình mỗi ngày.
	 */
	public record Hour(int hour, double activeUsers, double predictions) {
	}

}
