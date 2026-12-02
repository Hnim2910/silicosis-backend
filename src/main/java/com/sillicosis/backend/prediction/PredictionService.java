package com.sillicosis.backend.prediction;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.sillicosis.backend.common.ApiException;
import com.sillicosis.backend.common.InvalidFieldsException;
import com.sillicosis.backend.common.PageResponse;
import com.sillicosis.backend.config.AppProperties;
import com.sillicosis.backend.image.ImageProcessor;
import com.sillicosis.backend.image.ImageProcessor.ProcessedImage;
import com.sillicosis.backend.image.ImageStorage;
import com.sillicosis.backend.prediction.dto.PredictionRequest;
import com.sillicosis.backend.prediction.dto.PredictionResponse;
import com.sillicosis.backend.prediction.dto.PredictionResponse.Owner;
import com.sillicosis.backend.user.Gender;
import com.sillicosis.backend.user.User;
import com.sillicosis.backend.user.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lượt chẩn đoán: mỗi lần gửi = một dòng {@code predictions} (đầu vào + ảnh + kết quả), không sửa được. Lời gọi
 * service chẩn đoán (ảnh mất khoảng 10–20 giây trên CPU) nằm ngoài transaction. Dòng chỉ được ghi khi mô hình trả kết
 * quả (SUCCESS), hoặc khi quá thời gian chờ {@code app.predict.timeout} (FAILED + PREDICT_TIMEOUT, nhãn "Bị lỗi", thử
 * lại được). Các lỗi khác (service không chạy, dữ liệu/ảnh bị từ chối, phản hồi sai) không tạo dòng nào: trả lỗi API
 * để người dùng gửi lại. Quyền: chỉ chủ lượt chẩn đoán; người khác, kể cả ADMIN (chỉ quản lý tài khoản và xem thống
 * kê), nhận 404 như khi không tồn tại.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PredictionService {

	/** Số cột tối đa của {@code lamSang} (mô hình PG có khoảng 120 cột đầu vào). */
	static final int MAX_FIELDS = 200;

	/** Mục "đang chạy" bị bỏ quên lâu hơn mức này (quá xa PREDICT_TIMEOUT) thì bị dọn. */
	private static final Duration IN_FLIGHT_TTL = Duration.ofMinutes(10);

	private final PredictionRepository predictionRepository;

	private final UserRepository userRepository;

	private final ClinicalValidator clinicalValidator;

	private final ImageProcessor imageProcessor;

	private final ImageStorage imageStorage;

	private final PredictClient predictClient;

	private final JsonMapper jsonMapper;

	private final AppProperties props;

	private final Clock clock;

	/** Mã yêu cầu hợp lệ: chuỗi ngắn gồm chữ, số, gạch ngang (web dùng UUID). */
	private static final Pattern REQUEST_ID = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

	/** Lượt đang chạy: mã yêu cầu → người gửi, để chỉ người gửi đọc được tiến độ. Xoá khi xong (và dọn mục bỏ quên). */
	private final Map<String, InFlight> inFlight = new ConcurrentHashMap<>();

	private record InFlight(UUID userId, Instant started) {
	}

	/**
	 * Tạo lượt chẩn đoán cho chính người gửi: kiểm tra đầu vào, làm sạch ảnh, gọi model rồi lưu. Giới tính và năm
	 * sinh trong hồ sơ được chép vào {@code lamSang} (ghi đè giá trị client gửi nếu hồ sơ đã có).
	 */
	public PredictionResponse create(UUID actorId, PredictionRequest req, MultipartFile file) {
		return create(actorId, req, file, null);
	}

	/** Như trên; {@code requestId} (tuỳ chọn) cho phép người gửi hỏi tiến độ thật qua {@link #progress}. */
	public PredictionResponse create(UUID actorId, PredictionRequest req, MultipartFile file, String requestId) {
		String trackId = requestId != null && REQUEST_ID.matcher(requestId).matches() ? requestId : null;
		if (trackId != null) {
			Instant now = clock.instant();
			inFlight.values().removeIf(f -> f.started().isBefore(now.minus(IN_FLIGHT_TTL)));
			inFlight.put(trackId, new InFlight(actorId, now));
		}
		try {
			return doCreate(actorId, req, file, trackId);
		}
		finally {
			if (trackId != null) {
				inFlight.remove(trackId);
			}
		}
	}

	/**
	 * Bước đang chạy của lượt gửi kèm {@code requestId}, chỉ cho người gửi lượt đó. Mã lạ, của người khác hoặc đã xong
	 * đều trả rỗng (không phân biệt, để không lộ mã nào đang chạy).
	 */
	public Optional<String> progress(UUID actorId, String requestId) {
		InFlight f = requestId == null ? null : inFlight.get(requestId);
		if (f == null || !f.userId().equals(actorId)) {
			return Optional.empty();
		}
		return predictClient.progress(requestId);
	}

	private PredictionResponse doCreate(UUID actorId, PredictionRequest req, MultipartFile file, String requestId) {
		User user = activeUser(actorId);
		if (!props.predict().enabled()) {
			throw disabled();
		}
		PredictionRequest request = req == null ? new PredictionRequest(null, null) : req;
		Map<String, Object> lamSang = validate(request, user);
		ProcessedImage image = readImage(file);
		if (image == null && !hasValue(lamSang)) {
			throw ApiException.badRequest("EMPTY_SUBMISSION",
					"Vui lòng gửi ảnh X-quang hoặc ít nhất một thông tin lâm sàng.");
		}

		Prediction p = new Prediction();
		p.setUserId(user.getId());
		p.setCreatedBy(actorId);
		p.setExamDate(request.examDate() != null ? request.examDate() : today());
		p.setLamSang(withProfile(lamSang, user));
		if (image != null) {
			p.setImageContentType(image.contentType());
			p.setImageSizeBytes((long) image.bytes().length);
			p.setImageWidth(image.width());
			p.setImageHeight(image.height());
			p.setImageSha256(image.sha256());
		}
		long started = System.nanoTime();
		runModel(p, image == null ? null : image.bytes(), requestId);
		p.setDurationMs(elapsedMs(started));

		String storageKey = null;
		if (image != null) {
			storageKey = UUID.randomUUID().toString();
			imageStorage.write(storageKey, image.bytes());
			p.setImageStorageKey(storageKey);
		}
		Instant now = clock.instant();
		p.setCreatedAt(now);
		p.setUpdatedAt(now);
		Prediction saved;
		try {
			saved = predictionRepository.saveAndFlush(p);
		}
		catch (RuntimeException ex) {
			if (storageKey != null) {
				imageStorage.delete(storageKey);
			}
			throw ex;
		}
		logResult(saved, started);
		return PredictionResponse.from(saved, owner(user));
	}

	/**
	 * Chạy lại model cho một lượt FAILED, ghi đè kết quả trên chính dòng đó. Lượt SUCCESS → 409. Lỗi không phải hết giờ
	 * → trả lỗi API, dòng giữ nguyên.
	 */
	public PredictionResponse retry(UUID actorId, UUID id) {
		activeUser(actorId);
		Prediction p = owned(actorId, id);
		if (p.getStatus() != PredictionStatus.FAILED) {
			throw ApiException.conflict("PREDICTION_NOT_FAILED", "Chỉ thử lại được lượt chẩn đoán bị lỗi.");
		}
		if (!props.predict().enabled()) {
			throw disabled();
		}
		long started = System.nanoTime();
		byte[] bytes = null;
		boolean readable = true;
		if (p.hasImage()) {
			try {
				bytes = imageStorage.read(p.getImageStorageKey());
			}
			catch (RuntimeException ex) {
				readable = false;
			}
		}
		if (readable) {
			runModel(p, bytes, null);
		}
		else {
			p.applyFailure(PredictException.IMAGE_UNREADABLE);
		}
		p.setDurationMs(elapsedMs(started));
		p.setUpdatedAt(clock.instant());
		Prediction saved = predictionRepository.saveAndFlush(p);
		logResult(saved, started);
		return PredictionResponse.from(saved, owner(userRepository.findById(saved.getUserId()).orElse(null)));
	}

	/** Lượt chẩn đoán của chính người gọi, mới nhất trước. */
	public PageResponse<PredictionResponse> listMine(UUID actorId, Pageable pageable) {
		User user = activeUser(actorId);
		Owner owner = owner(user);
		return PageResponse.of(predictionRepository.findByUserIdAndDeletedAtIsNull(user.getId(), pageable),
				p -> PredictionResponse.from(p, owner));
	}

	public PredictionResponse get(UUID actorId, UUID id) {
		activeUser(actorId);
		Prediction p = owned(actorId, id);
		return PredictionResponse.from(p, owner(userRepository.findById(p.getUserId()).orElse(null)));
	}

	/** Nội dung ảnh X-quang của lượt chẩn đoán; lượt không có ảnh → 404. */
	public ImageContent image(UUID actorId, UUID id) {
		activeUser(actorId);
		Prediction p = owned(actorId, id);
		if (!p.hasImage()) {
			throw ApiException.notFound("Lượt chẩn đoán này không có ảnh.");
		}
		return new ImageContent(p.getImageContentType(), imageStorage.read(p.getImageStorageKey()));
	}

	/** Xoá mềm; tệp ảnh được giữ lại cùng bản ghi (dữ liệu y tế). */
	public void delete(UUID actorId, UUID id) {
		activeUser(actorId);
		Prediction p = owned(actorId, id);
		Instant now = clock.instant();
		p.setDeletedAt(now);
		p.setUpdatedAt(now);
		predictionRepository.saveAndFlush(p);
	}

	public static ApiException disabled() {
		return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PREDICT_DISABLED", "Chức năng chẩn đoán đang tắt.");
	}

	// ---------- Nội bộ ----------

	/** Kết quả → SUCCESS; hết giờ chờ → FAILED PREDICT_TIMEOUT; lỗi khác → {@link ApiException}, không ghi gì. */
	private void runModel(Prediction p, byte[] image, String requestId) {
		try {
			p.applySuccess(predictClient.predict(p.getLamSang(), image, p.getImageContentType(), requestId));
		}
		catch (PredictException ex) {
			if (!PredictException.TIMEOUT.equals(ex.getCode())) {
				log.warn("Prediction not saved: {}", ex.getCode());
				throw failure(ex.getCode());
			}
			p.applyFailure(ex.getCode());
		}
	}

	/** Lỗi của service chẩn đoán (trừ hết giờ) thành lỗi API; thông báo không chứa dữ liệu đã nhập. */
	static ApiException failure(String code) {
		return switch (code) {
			case PredictException.INVALID_INPUT -> ApiException.badRequest(code,
					"Mô hình không nhận được thông tin lâm sàng đã nhập. Vui lòng kiểm tra lại các ô rồi gửi lại.");
			case PredictException.NOT_CHEST_XRAY -> ApiException.badRequest(code,
					"Ảnh không phải phim X-quang phổi hợp lệ. Vui lòng chọn phim X-quang ngực thẳng rồi chẩn đoán lại.");
			case PredictException.IMAGE_REJECTED -> ApiException.badRequest(code,
					"Mô hình không đọc được ảnh X-quang này. Vui lòng chọn ảnh khác rồi gửi lại.");
			case PredictException.BAD_RESPONSE -> new ApiException(HttpStatus.BAD_GATEWAY, code,
					"Hệ thống chẩn đoán trả kết quả không hợp lệ. Vui lòng thử lại sau.");
			case PredictException.DISABLED -> disabled();
			default -> new ApiException(HttpStatus.SERVICE_UNAVAILABLE, PredictException.UNAVAILABLE,
					"Hệ thống chẩn đoán đang không phản hồi. Vui lòng thử lại sau.");
		};
	}

	/** Quy tắc phụ thuộc hồ sơ và giới hạn của {@code lamSang}; trả bản sao {@code lamSang} đã kiểm tra. */
	private Map<String, Object> validate(PredictionRequest req, User user) {
		Map<String, String> errors = new LinkedHashMap<>();
		if (user.getBirthDate() != null && req.examDate() != null && req.examDate().isBefore(user.getBirthDate())) {
			errors.put("examDate", "Ngày khám không được trước ngày sinh.");
		}
		Map<String, Object> lamSang = new LinkedHashMap<>();
		Object raw = req.lamSang();
		if (raw instanceof Map<?, ?> map) {
			if (map.size() > MAX_FIELDS) {
				errors.put(ClinicalValidator.KEY, "Thông tin lâm sàng tối đa " + MAX_FIELDS + " trường.");
			}
			else if (jsonMapper.writeValueAsBytes(map).length > props.prediction().lamSangMaxSize().toBytes()) {
				errors.put(ClinicalValidator.KEY, "Thông tin lâm sàng tối đa "
						+ props.prediction().lamSangMaxSize().toKilobytes() + " KB.");
			}
			else {
				for (Map.Entry<?, ?> e : map.entrySet()) {
					Object v = e.getValue();
					if (v instanceof Map<?, ?> || v instanceof Collection<?>) {
						errors.put(ClinicalValidator.KEY + "." + e.getKey(), "Kiểu giá trị không hợp lệ.");
					}
					else {
						lamSang.put(String.valueOf(e.getKey()), v);
					}
				}
				if (errors.isEmpty()) {
					errors.putAll(clinicalValidator.validate(lamSang));
				}
			}
		}
		else {
			// lamSang không phải đối tượng JSON -> lỗi; null = không gửi thông tin lâm sàng.
			errors.putAll(clinicalValidator.validate(raw));
		}
		if (!errors.isEmpty()) {
			throw new InvalidFieldsException(errors);
		}
		return lamSang;
	}

	private ProcessedImage readImage(MultipartFile file) {
		if (file == null || file.isEmpty()) {
			return null;
		}
		try {
			return imageProcessor.process(file.getBytes());
		}
		catch (IOException ex) {
			throw ApiException.badRequest("INVALID_IMAGE", "Không thể đọc tệp ảnh.");
		}
	}

	/**
	 * Phần hành chính lấy theo hồ sơ (web khoá hai ô này): năm sinh theo ngày sinh, giới tính Nam/Nữ ghi đè giá trị
	 * client gửi. Hồ sơ chưa có (hoặc giới tính "khác") thì giữ giá trị client gửi.
	 */
	static Map<String, Object> withProfile(Map<String, Object> lamSang, User user) {
		Map<String, Object> input = new LinkedHashMap<>(lamSang);
		if (user.getGender() == Gender.MALE) {
			input.put("gioitinh", "Nam");
		}
		else if (user.getGender() == Gender.FEMALE) {
			input.put("gioitinh", "Nu");
		}
		if (user.getBirthDate() != null) {
			input.put("namsinh", user.getBirthDate().getYear());
		}
		return input;
	}

	private static boolean isBlank(Object v) {
		return v == null || v instanceof String s && s.isBlank();
	}

	/** Có ít nhất một giá trị không rỗng. */
	static boolean hasValue(Map<String, Object> lamSang) {
		return lamSang.values().stream().anyMatch(v -> !isBlank(v));
	}

	/** Chỉ chủ lượt chẩn đoán; người khác (kể cả ADMIN) nhận 404 như khi không tồn tại. */
	private Prediction owned(UUID actorId, UUID id) {
		Prediction p = predictionRepository.findByIdAndDeletedAtIsNull(id).orElseThrow(PredictionService::notFound);
		if (!actorId.equals(p.getUserId())) {
			throw notFound();
		}
		return p;
	}

	private User activeUser(UUID userId) {
		User user = userRepository.findByIdAndDeletedAtIsNull(userId)
			.orElseThrow(() -> ApiException.notFound("Không tìm thấy người dùng."));
		if (!user.isEnabled()) {
			throw ApiException.forbidden("ACCOUNT_DISABLED", "Tài khoản đã bị khoá. Vui lòng liên hệ quản trị viên.");
		}
		return user;
	}

	private Owner owner(User user) {
		if (user == null) {
			return null;
		}
		return new Owner(user.getId(), user.getCode(), user.getFullName());
	}

	private LocalDate today() {
		return LocalDate.ofInstant(clock.instant(), clock.getZone());
	}

	private static int elapsedMs(long started) {
		return (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - started) / 1_000_000);
	}

	/** Không log điểm, kết luận, chỉ số lâm sàng hay nội dung ảnh. */
	private static void logResult(Prediction p, long started) {
		log.info("Prediction {}: {}{} in {} ms", p.getId(), p.getStatus(),
				p.getErrorCode() == null ? "" : " " + p.getErrorCode(), (System.nanoTime() - started) / 1_000_000);
	}

	private static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "PREDICTION_NOT_FOUND", "Không tìm thấy lượt chẩn đoán.");
	}

	public record ImageContent(String contentType, byte[] bytes) {
	}

}
