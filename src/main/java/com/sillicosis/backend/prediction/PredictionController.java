package com.sillicosis.backend.prediction;

import java.net.URI;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.sillicosis.backend.common.PageResponse;
import com.sillicosis.backend.prediction.PredictionService.ImageContent;
import com.sillicosis.backend.prediction.dto.PredictionRequest;
import com.sillicosis.backend.prediction.dto.PredictionResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Lượt chẩn đoán (mô hình PG). Chỉ chủ lượt chẩn đoán; người khác, kể cả ADMIN, nhận 404. */
@RestController
@RequestMapping("/api/predictions")
@RequiredArgsConstructor
@Tag(name = "Lượt chẩn đoán")
@SecurityRequirement(name = "bearerAuth")
public class PredictionController {

	private final PredictionService predictionService;

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@Operation(summary = "Gửi một lượt chẩn đoán: phần data (JSON {examDate, lamSang}) và/hoặc phần file (ảnh X-quang)."
			+ " Chạy model rồi lưu; lỗi service vẫn trả 201 với status FAILED. Không có gì để chẩn đoán → 400 EMPTY_SUBMISSION")
	public ResponseEntity<PredictionResponse> create(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestPart(value = "data", required = false) PredictionRequest data,
			@RequestPart(value = "file", required = false) MultipartFile file,
			@RequestHeader(value = "X-Request-Id", required = false) String requestId) {
		PredictionResponse created = predictionService.create(userId(jwt), data, file, requestId);
		return ResponseEntity.created(URI.create("/api/predictions/" + created.id())).body(created);
	}

	@GetMapping("/progress/{requestId}")
	@Operation(summary = "Tiến độ thật của lượt chẩn đoán đang chạy (mã gửi trong header X-Request-Id của POST). Trả"
			+ " {stage}: received, check, ocr, features, scoring; null khi chưa có, đã xong hoặc không phải của bạn")
	public ProgressResponse progress(@AuthenticationPrincipal Jwt jwt, @PathVariable String requestId) {
		return new ProgressResponse(predictionService.progress(userId(jwt), requestId).orElse(null));
	}

	@GetMapping
	@Operation(summary = "Lượt chẩn đoán của tôi, mới nhất trước")
	public PageResponse<PredictionResponse> listMine(@AuthenticationPrincipal Jwt jwt,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
		return predictionService.listMine(userId(jwt), pageable(page, size));
	}

	@GetMapping("/{id}")
	@Operation(summary = "Chi tiết một lượt chẩn đoán")
	public PredictionResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return predictionService.get(userId(jwt), id);
	}

	@GetMapping("/{id}/image")
	@Operation(summary = "Tải ảnh X-quang của lượt chẩn đoán; không có ảnh → 404")
	public ResponseEntity<byte[]> image(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		ImageContent content = predictionService.image(userId(jwt), id);
		return ResponseEntity.ok()
			.contentType(MediaType.parseMediaType(content.contentType()))
			.header(HttpHeaders.CACHE_CONTROL, "private, no-store")
			.header("X-Content-Type-Options", "nosniff")
			.body(content.bytes());
	}

	@PostMapping("/{id}/retry")
	@Operation(summary = "Chạy lại model cho lượt bị lỗi (FAILED), ghi đè kết quả trên chính lượt đó. Lượt đã thành công"
			+ " → 409 PREDICTION_NOT_FAILED; tắt chẩn đoán → 503 PREDICT_DISABLED")
	public PredictionResponse retry(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		return predictionService.retry(userId(jwt), id);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Xoá mềm lượt chẩn đoán")
	public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
		predictionService.delete(userId(jwt), id);
	}

	/** Bước đang chạy; null khi chưa có thông tin. */
	public record ProgressResponse(String stage) {
	}

	private static Pageable pageable(int page, int size) {
		return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
				Sort.by(Sort.Direction.DESC, "examDate", "createdAt"));
	}

	private static UUID userId(Jwt jwt) {
		return UUID.fromString(jwt.getSubject());
	}

}
