package com.sillicosis.backend.prediction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

/** Kiểm {@code lamSang} theo danh sách cột của mô hình PG; schema và dữ liệu đều là dữ liệu giả. */
class ClinicalValidatorTest {

	private static final PredictClient.Schema SCHEMA = new PredictClient.Schema(
			Map.of("ho", "muc", "fvctt", "so", "cviec", "chu", "gioitinh", "muc", "bnn", "muc"),
			Map.of("ho", List.of("Co", "Khong"), "gioitinh", List.of("Nam", "Nu"), "bnn", List.of("0", "1")),
			List.of("bmi", "fev1_fvc", "cviec_lv"));

	private static ClinicalValidator validator(Optional<PredictClient.Schema> schema) {
		PredictClient client = mock(PredictClient.class);
		when(client.schema()).thenReturn(schema);
		return new ClinicalValidator(client);
	}

	@Test
	void validInputPasses() {
		Map<String, Object> in = new LinkedHashMap<>();
		in.put("ho", "Co");
		in.put("fvctt", "3,2");
		in.put("cviec", "cong nhan");
		in.put("bnn", 1);
		in.put("gioitinh", "");
		assertThat(validator(Optional.of(SCHEMA)).validate(in)).isEmpty();
	}

	@Test
	void nothingIsRequiredAndWithoutSchemaNothingIsChecked() {
		ClinicalValidator v = validator(Optional.empty());
		assertThat(v.validate(null)).isEmpty();
		assertThat(v.validate(Map.of("ho", "Co"))).isEmpty();
	}

	@Test
	void openColumnsAcceptTypedTextButOthersDoNot() {
		PredictClient.Schema schema = new PredictClient.Schema(Map.of("tsnoi", "muc", "n1", "muc", "ho", "muc"),
				Map.of("tsnoi", List.of("KHONG", "THA"), "n1", List.of("thinh thoang"), "ho", List.of("Co", "Khong")),
				List.of());
		ClinicalValidator v = validator(Optional.of(schema));
		assertThat(v.validate(Map.of("tsnoi", "Viêm loét dạ dày", "n1", "Ho về sáng"))).isEmpty();
		assertThat(v.validate(Map.of("tsnoi", "x".repeat(501)))).containsOnlyKeys("lamSang.tsnoi");
		assertThat(v.validate(Map.of("ho", "Ho về sáng"))).containsOnlyKeys("lamSang.ho");
	}

	@Test
	void codebookLabelsAreAcceptedBesideTheLearnedLevels() {
		PredictClient.Schema schema = new PredictClient.Schema(Map.of("loaidom", "muc", "longnguc", "muc"),
				Map.of("loaidom", List.of("Dom nhay", "Dom mu"), "longnguc", List.of("Can doi")), List.of());
		ClinicalValidator v = validator(Optional.of(schema));
		assertThat(v.validate(Map.of("loaidom", "Dom ba dau", "longnguc", "Khong can doi"))).isEmpty();
		assertThat(v.validate(Map.of("loaidom", "Dom xanh"))).containsOnlyKeys("lamSang.loaidom");
	}

	@Test
	void tinhIsNoLongerAModelField() {
		assertThat(validator(Optional.of(SCHEMA)).validate(Map.of("tinh", "Thai Nguyen", "ho", "Co")))
			.containsOnlyKeys("lamSang.tinh")
			.containsEntry("lamSang.tinh", "Trường không có trong mô hình.");
	}

	@Test
	void unknownDerivedAndInvalidValuesAreRejected() {
		Map<String, String> errors = validator(Optional.of(SCHEMA)).validate(Map.of("fvc", "3", "bmi", 22,
				"cviec_lv", "lv1", "ho", "Có", "fvctt", "abc", "bnn", 2, "cviec", "x".repeat(501)));
		assertThat(errors).containsOnlyKeys("lamSang.fvc", "lamSang.bmi", "lamSang.cviec_lv", "lamSang.ho",
				"lamSang.fvctt", "lamSang.bnn", "lamSang.cviec");
		assertThat(errors.get("lamSang.fvc")).isEqualTo("Trường không có trong mô hình.");
		assertThat(errors.get("lamSang.bmi")).contains("tự tính");
		// Thông báo không chứa giá trị người dùng nhập
		assertThat(errors.values()).noneMatch(m -> m.contains("Có") || m.contains("abc"));
	}

	@Test
	void notAnObjectIsRejected() {
		assertThat(validator(Optional.of(SCHEMA)).validate(List.of(1, 2))).containsOnlyKeys("lamSang");
	}

	@Test
	void resultValidation() {
		var clinical = clinical(0.3, 0.0631, true);
		assertThat(clinical.isValid(false)).isTrue();
		assertThat(clinical.isValid(true)).isFalse();
		var image = film(0.04, 0.0631, 0.3);
		assertThat(image.isValid(true)).isTrue();
		// An older AI service sends none of the three: accepted (the screening just has no component scores).
		assertThat(film(null, null, null).isValid(true)).isTrue();
		// Sent at all, they must all be there and in range.
		assertThat(film(null, 0.0631, 0.3).isValid(true)).isFalse();
		assertThat(film(0.04, null, 0.3).isValid(true)).isFalse();
		assertThat(film(0.04, 1.0, 0.3).isValid(true)).isFalse();
		assertThat(film(0.04, 0.0631, null).isValid(true)).isFalse();
		assertThat(film(0.04, 0.0631, 1.2).isValid(true)).isFalse();
		assertThat(clinical(1.7, 0.0631, true).isValid(false)).isFalse();
		assertThat(new PredictClient.Result("ketqua", 0.3, List.of(), false, "khong_phim", 0.0631, true, null, null,
				null, null, List.of()).isValid(false)).isFalse();
		assertThat(new PredictClient.Result("ketqua", 0.3, List.of(0.3), false, "khong_phim", 0.0631, true,
				null, null, null, Map.of("RU", 0.5), List.of()).isValid(false)).isFalse();
		assertThat(new PredictClient.Result("ketqua", 0.3, List.of(0.3), false, "khong_phim", 0.0631, true, null, null,
				null, null, null).isValid(false)).isFalse();
	}

	@Test
	void thresholdGroupAndLabelMustBeConsistent() {
		assertThat(clinical(0.0631, 0.0631, true).isValid(false)).isTrue(); // đúng bằng ngưỡng = Có nguy cơ
		assertThat(clinical(0.05, 0.0631, false).isValid(false)).isTrue();
		assertThat(clinical(0.3, 0.0631, false).isValid(false)).isFalse(); // nhãn ngược với phép so sánh
		assertThat(clinical(0.3, null, true).isValid(false)).isFalse();
		assertThat(clinical(0.3, 0.0, true).isValid(false)).isFalse();
		assertThat(clinical(0.3, 1.0, false).isValid(false)).isFalse();
		assertThat(clinical(0.3, 0.0631, null).isValid(false)).isFalse();
		assertThat(new PredictClient.Result("ketqua", 0.3, List.of(0.3), false, "co_phim", 0.0631, true, null, null,
				null, null, List.of()).isValid(false)).isFalse(); // nhóm không khớp việc có ảnh
	}

	private static PredictClient.Result film(Double lamSang, Double nguongLamSang, Double anh) {
		return new PredictClient.Result("ketqua", 0.1, List.of(0.1), true, "co_phim", 0.1627, false, lamSang,
				nguongLamSang, anh, Map.of("RU", 0.5), List.of("Cảnh báo thử"));
	}

	private static PredictClient.Result clinical(Double p, Double nguong, Boolean bao) {
		return new PredictClient.Result("ketqua", p, List.of(0.2, 0.4), false, "khong_phim", nguong, bao, null, null,
				null, null, List.of());
	}

}
