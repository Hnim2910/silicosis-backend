package com.sillicosis.backend.prediction.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.sillicosis.backend.prediction.Prediction;
import com.sillicosis.backend.prediction.PredictionStatus;

/**
 * Một lượt chẩn đoán (mô hình PG-noctx, nhãn ketqua). {@code xacSuat}: xác suất ketqua = 1 đã hiệu chỉnh (0–1);
 * {@code nguong}: ngưỡng sàng lọc của nhóm (có phim 0,1627 / không phim 0,0631); {@code baoNguyCo}: true = "Có nguy
 * cơ" ({@code xacSuat >= nguong}), false = "Nguy cơ thấp"; {@code xacSuatTheoFold}: xác suất của từng mô hình fold;
 * {@code chuYVung}: mức chú ý trên 6 vùng phổi, chỉ để tham khảo, null khi không có ảnh; {@code canhBao}: các câu cảnh
 * báo của mô hình, nên hiện nguyên. Chỉ lượt có phim: {@code xacSuatLamSang} / {@code nguongLamSang} (cùng mô hình
 * chạy không kèm ảnh, so với ngưỡng nhóm không phim) và {@code xacSuatAnh} (thử nghiệm, chỉ từ ảnh, không có ngưỡng);
 * null với lượt không phim và lượt có phim tạo trước khi có các trường này. Khi status FAILED chỉ có
 * {@code errorCode}. {@code image} null khi không gửi ảnh; nội dung tải qua {@code GET /api/predictions/{id}/image}.
 */
public record PredictionResponse(UUID id, Owner user, LocalDate examDate, Map<String, Object> lamSang,
		ImageInfo image, PredictionStatus status, String errorCode, Double xacSuat, Double nguong, Boolean baoNguyCo,
		Double xacSuatLamSang, Double nguongLamSang, Double xacSuatAnh, List<Double> xacSuatTheoFold, Boolean coAnh, Map<String, Double> chuYVung, List<String> canhBao,
		String modelName, String modelVersion, Instant createdAt, Instant updatedAt, boolean experimental,
		String disclaimer) {

	public static final String DISCLAIMER = "Công cụ hỗ trợ sàng lọc thử nghiệm; kết quả không thay thế "
			+ "chẩn đoán và đánh giá của bác sĩ.";

	public static PredictionResponse from(Prediction p, Owner owner) {
		ImageInfo image = p.hasImage()
				? new ImageInfo(p.getImageContentType(), p.getImageSizeBytes(), p.getImageWidth(), p.getImageHeight())
				: null;
		return new PredictionResponse(p.getId(), owner, p.getExamDate(), p.getLamSang(), image, p.getStatus(),
				p.getErrorCode(), p.getXacSuat(), p.getNguong(), p.getBaoNguyCo(), p.getXacSuatLamSang(), p.getNguongLamSang(), p.getXacSuatAnh(),
				p.getXacSuatTheoFold(), p.getCoAnh(), p.getChuYVung(),
				p.getCanhBao(), p.getModelName(), p.getModelVersion(), p.getCreatedAt(), p.getUpdatedAt(), true, DISCLAIMER);
	}

	/** Không in chỉ số lâm sàng, kết quả hay họ tên. */
	@Override
	public String toString() {
		return "PredictionResponse[id=" + id + ", status=" + status + "]";
	}

	/** Người được chẩn đoán; đủ để danh sách của ADMIN hiển thị mà không phải gọi thêm. */
	public record Owner(UUID id, String code, String fullName) {

		@Override
		public String toString() {
			return "Owner[id=" + id + "]";
		}

	}

	public record ImageInfo(String contentType, long sizeBytes, int width, int height) {
	}

}
