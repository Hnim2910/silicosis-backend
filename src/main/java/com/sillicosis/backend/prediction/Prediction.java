package com.sillicosis.backend.prediction;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Một lượt chẩn đoán: đầu vào lâm sàng, ảnh X-quang (tuỳ chọn) và kết quả mô hình PG. Đầu vào không sửa được —
 * đổi thông tin thì tạo lượt mới; chỉ phần kết quả được ghi lại khi thử lại một lượt FAILED. Cố ý không có toString()
 * để chỉ số lâm sàng và kết quả không lọt vào log.
 */
@Entity
@Table(name = "predictions")
@Getter
@Setter
@NoArgsConstructor
public class Prediction {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(name = "user_id", nullable = false, updatable = false)
	private UUID userId;

	@Column(name = "exam_date", nullable = false, updatable = false)
	private LocalDate examDate;

	/** {tên_cột: giá_trị} theo các cột mô hình PG nhận (không có tỉnh), đã kèm giới tính/năm sinh chép từ hồ sơ. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "lam_sang", nullable = false, updatable = false, columnDefinition = "jsonb")
	private Map<String, Object> lamSang = new LinkedHashMap<>();

	@Column(name = "image_storage_key", updatable = false, length = 100)
	private String imageStorageKey;

	@Column(name = "image_content_type", updatable = false, length = 30)
	private String imageContentType;

	@Column(name = "image_size_bytes", updatable = false)
	private Long imageSizeBytes;

	@Column(name = "image_width", updatable = false)
	private Integer imageWidth;

	@Column(name = "image_height", updatable = false)
	private Integer imageHeight;

	@Column(name = "image_sha256", updatable = false, length = 64)
	private String imageSha256;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private PredictionStatus status;

	@Column(name = "error_code", length = 40)
	private String errorCode;

	/** Xác suất ketqua = 1 (đã hiệu chỉnh). */
	@Column(name = "xac_suat")
	private Double xacSuat;

	/** Ngưỡng của nhóm có phim / không phim mà mô hình dùng cho lượt này. */
	@Column(name = "nguong")
	private Double nguong;

	/** TRUE = "Có nguy cơ" (xacSuat >= nguong), FALSE = "Nguy cơ thấp". */
	@Column(name = "bao_nguy_co")
	private Boolean baoNguyCo;

	/** Chỉ lượt có phim: điểm của cùng mô hình chạy không kèm ảnh (như một lượt chỉ lâm sàng). */
	@Column(name = "xac_suat_lam_sang")
	private Double xacSuatLamSang;

	/** Chỉ lượt có phim: ngưỡng của nhóm không phim, để so với {@link #xacSuatLamSang}. */
	@Column(name = "nguong_lam_sang")
	private Double nguongLamSang;

	/**
	 * Chỉ lượt có phim, THỬ NGHIỆM: điểm của cùng mô hình chạy với ảnh và bỏ trống lâm sàng. Mô hình chưa học kiểu đầu
	 * vào này; không có ngưỡng, chưa được kiểm chứng.
	 */
	@Column(name = "xac_suat_anh")
	private Double xacSuatAnh;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "xac_suat_theo_fold", columnDefinition = "jsonb")
	private List<Double> xacSuatTheoFold;

	@Column(name = "co_anh")
	private Boolean coAnh;

	/** Mức chú ý trên 6 vùng phổi (chỉ để tham khảo); null khi không có ảnh. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "chu_y_vung", columnDefinition = "jsonb")
	private Map<String, Double> chuYVung;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "canh_bao", columnDefinition = "jsonb")
	private List<String> canhBao;

	@Column(name = "model_name", length = 100)
	private String modelName;

	@Column(name = "model_version", length = 64)
	private String modelVersion;

	/** Thời gian chạy mô hình (mili giây), cho thống kê hiệu năng; null với lượt tạo trước khi có cột này. */
	@Column(name = "duration_ms")
	private Integer durationMs;

	@Column(name = "created_by", updatable = false)
	private UUID createdBy;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	/** Đặt từ Clock của ứng dụng để thứ tự "mới nhất" ổn định. */
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	public boolean hasImage() {
		return imageStorageKey != null;
	}

	/** Ghi kết quả thành công; xoá mã lỗi của lần thử trước (nếu có). */
	void applySuccess(PredictClient.Outcome outcome) {
		PredictClient.Result r = outcome.result();
		status = PredictionStatus.SUCCESS;
		errorCode = null;
		xacSuat = r.xacSuat();
		nguong = r.nguong();
		baoNguyCo = r.baoNguyCo();
		boolean film = Boolean.TRUE.equals(r.coAnh());
		xacSuatLamSang = film ? r.xacSuatLamSang() : null;
		nguongLamSang = film ? r.nguongLamSang() : null;
		xacSuatAnh = film ? r.xacSuatAnh() : null;
		xacSuatTheoFold = List.copyOf(r.xacSuatTheoFold());
		coAnh = r.coAnh();
		chuYVung = r.chuYVung() == null ? null : new LinkedHashMap<>(r.chuYVung());
		canhBao = List.copyOf(r.canhBao());
		modelName = outcome.modelName();
		modelVersion = outcome.modelVersion();
	}

	void applyFailure(String code) {
		status = PredictionStatus.FAILED;
		errorCode = code;
		xacSuat = null;
		nguong = null;
		baoNguyCo = null;
		xacSuatLamSang = null;
		nguongLamSang = null;
		xacSuatAnh = null;
		xacSuatTheoFold = null;
		coAnh = null;
		chuYVung = null;
		canhBao = null;
		modelName = null;
		modelVersion = null;
	}

}
