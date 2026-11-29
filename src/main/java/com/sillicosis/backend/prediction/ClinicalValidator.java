package com.sillicosis.backend.prediction;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Kiểm tra {@code lamSang} của lượt chẩn đoán trước khi lưu, theo danh sách cột của mô hình PG ({@code GET /schema}
 * của predict/, bản PG-noctx):
 * <ul>
 * <li>Cột không có trong mô hình (kể cả {@code tinh}, bản noctx không dùng tỉnh), hoặc cột mô hình tự tính
 * ({@code bmi}, {@code fev1_fvc}, {@code *_lv}) → lỗi.</li>
 * <li>Số chấp nhận dấu phẩy thập phân; chữ tự do tối đa 500 ký tự; cột danh mục phải đúng một mức mô hình nhận ra
 * hoặc một nhãn của codebook ({@link #CODEBOOK}), trừ các cột {@link #OPEN} nhận cả chữ tự nhập.</li>
 * </ul>
 * Rỗng/null = bỏ trống. Danh sách cột lấy từ {@code GET /schema} một lần rồi giữ lại; nếu service chưa chạy thì bỏ qua
 * bước này (lúc chẩn đoán FastAPI vẫn kiểm, sai thì dòng FAILED PREDICT_INVALID_INPUT).
 */
@Component
@RequiredArgsConstructor
public class ClinicalValidator {

	public static final String KEY = "lamSang";

	/**
	 * Cột danh mục nhận cả chữ tự nhập (tiền sử bệnh, ô "ghi rõ" của câu trả lời "Khác"): trong phiếu gốc là chữ tự do,
	 * mô hình chỉ học các mức hay gặp và đọc chữ khác là "có ghi nhưng không nhận ra" (FastAPI chỉ cảnh báo
	 * UNRECOGNIZED_VALUE). Chỉ giới hạn độ dài.
	 */
	static final Set<String> OPEN = Set.of("benhhh", "tsnoi", "tsngoai", "n1", "n2", "n3");

	private static final Set<String> CO_KHONG = Set.of("Co", "Khong");

	private static final Set<String> THOI_DIEM = Set.of("Ban ngay", "Ban dem", "Ca ngay va dem");

	private static final Set<String> BAO_HO = Set.of("Rat thuong xuyen", "Thuong xuyen", "Thinh thoang", "Hiem khi",
			"Khong su dung");

	/**
	 * Nhãn của tab Value Labels trong Dataset1_DTA_Codebook.xlsx (dạng không dấu, như dữ liệu gốc) cho các cột danh mục
	 * của mô hình. Một số nhãn quá hiếm nên mô hình không học thành mức riêng (ví dụ "Dom mau", "Khong can doi"); mô
	 * hình đọc chúng là "có ghi nhưng không nhận ra", giống lúc học, nên vẫn được nhận. Cột vùng phổi (rungt1…, vtam2…)
	 * là kiểu {@code chu} nên không cần ở đây.
	 */
	static final Map<String, Set<String>> CODEBOOK = codebook();

	private static Map<String, Set<String>> codebook() {
		Map<String, Set<String>> m = new java.util.HashMap<>();
		for (String col : List.of("cv5nam", "tiensuhh", "A12", "ho", "khacdom", "khotho", "daunguc", "daulan", "chaymui",
				"khan", "khokhe", "metmoi", "sutcan", "ran", "ranam", "ranno", "ranrit", "ranngay", "vtam1", "vtam4")) {
			m.put(col, CO_KHONG);
		}
		for (String col : List.of("tdho", "tdkhacdo", "tdkhotho")) {
			m.put(col, THOI_DIEM);
		}
		for (String col : List.of("F4mu", "F4ung", "F4KhauTrang", "F4gang", "F4BHLD", "F4Kinh")) {
			m.put(col, BAO_HO);
		}
		m.put("gioitinh", Set.of("Nam", "Nu"));
		m.put("hutthuoc", Set.of("Co hut thuoc", "Khong hut thuoc"));
		m.put("A6", Set.of("Chua ket hon", "Da ket hon va dang chung song", "Li than", "Goa", "Li di", "Khac"));
		m.put("A7", Set.of("VLXD", "Khai thac/che bien quang", "Khai thac, che tac da", "Luyen kim",
				"SX gom/su/thuy tinh", "Khai thac da Granit", "Khac"));
		m.put("A10", Set.of("Hop dong toan thoi gian", "Hop dong ban thoi gian", "Vien chuc", "Khac"));
		m.put("A11", Set.of("Hop dong ngan han", "Hop dong dai han", "Khong ky hop dong", "Vien chuc", "Khac"));
		m.put("tsho", Set.of("Lien tuc", "Tung con", "Khac"));
		m.put("loaidom", Set.of("Dom nhay", "Dom mu", "Dom mau", "Dom ba dau"));
		m.put("mdkhotho", Set.of("Kho tho tung con", "Kho tho khi gang suc", "Kho tho khi lam viec nhe",
				"Kho tho thuong xuyen, ca khi nghi ngoi"));
		m.put("vitridau", Set.of("Nguc phai", "Nguc trai", "Hai ben nguc", "Dau sau xuong uc"));
		m.put("tcdau", Set.of("De ep", "Xiet chat", "Nhu dao dam", "Khac"));
		m.put("ytodau", Set.of("Khi gang suc", "Khi nghi ngoi", "Khac"));
		m.put("longnguc", Set.of("Can doi", "Khong can doi", "Khac"));
		m.put("khoangls", Set.of("Binh thuong", "Gian rong", "Hep", "Khac"));
		m.put("rungthan", Set.of("Binh thuong", "Tang", "Giam", "Vua tang vua giam"));
		m.put("go", Set.of("Binh thuong", "Go duc", "Go vang", "Ca go duc va go vang"));
		m.put("riraopn", Set.of("Binh thuong", "Giam", "Khac"));
		return Map.copyOf(m);
	}

	/** Cột mô hình tự tính (dùng khi /schema không trả {@code derived}). */
	static final Set<String> DERIVED = Set.of("bmi", "fev1_fvc", "cviec_lv", "pxuong_lv", "cviec1_lv", "cviec2_lv");

	static final int MAX_TEXT = 500;

	private final PredictClient predictClient;

	private final AtomicReference<PredictClient.Schema> cache = new AtomicReference<>();

	/** Lỗi theo khoá {@code lamSang.<cột>}; thông báo không chứa giá trị đã nhập. {@code null} = không gửi gì. */
	public Map<String, String> validate(Object lamSang) {
		Map<String, String> errors = new LinkedHashMap<>();
		if (lamSang != null && !(lamSang instanceof Map<?, ?>)) {
			errors.put(KEY, "Thông tin lâm sàng phải là một đối tượng JSON {tên_cột: giá_trị}.");
			return errors;
		}
		Map<?, ?> map = lamSang == null ? Map.of() : (Map<?, ?>) lamSang;
		Optional<PredictClient.Schema> schema = schema();
		if (schema.isEmpty()) {
			return errors;
		}
		Map<String, String> kind = schema.get().kind();
		Map<String, List<String>> levels = schema.get().levels();
		List<String> derived = schema.get().derived();
		for (Map.Entry<?, ?> e : map.entrySet()) {
			String col = String.valueOf(e.getKey());
			String err = derived.contains(col) ? "Trường do mô hình tự tính, không gửi lên."
					: check(OPEN.contains(col) && "muc".equals(kind.get(col)) ? "chu" : kind.get(col),
							allowed(levels.get(col), CODEBOOK.get(col)), e.getValue());
			if (err != null) {
				errors.put(KEY + "." + col, err);
			}
		}
		return errors;
	}

	/** Mức mô hình nhận ra, rồi các nhãn codebook chưa có trong đó. */
	private static List<String> allowed(List<String> levels, Set<String> codebook) {
		if (codebook == null) {
			return levels;
		}
		List<String> out = new java.util.ArrayList<>(levels == null ? List.of() : levels);
		codebook.stream().sorted().filter(c -> !out.contains(c)).forEach(out::add);
		return out;
	}

	private static String check(String kind, List<String> allowed, Object v) {
		if (kind == null) {
			return "Trường không có trong mô hình.";
		}
		if (v == null || v instanceof String s && s.isBlank()) {
			return null;
		}
		if (v instanceof Map<?, ?> || v instanceof List<?> || v instanceof Boolean) {
			return "Kiểu giá trị không hợp lệ.";
		}
		String s = String.valueOf(v).strip();
		if (!"so".equals(kind) && s.length() > MAX_TEXT) {
			return "Tối đa " + MAX_TEXT + " ký tự.";
		}
		return switch (kind) {
			case "so" -> parse(s) == null ? "Phải là số." : null;
			case "chu" -> null;
			default -> allowed != null && matches(s, allowed) ? null
					: "Giá trị không thuộc danh sách cho phép: " + String.join(" | ", allowed == null ? List.of() : allowed);
		};
	}

	/** Như {@code _match} bên Python (predict/app/pg.py): 1 / "1" / "1.0" đều khớp mức "1". */
	private static boolean matches(String s, List<String> allowed) {
		if (allowed.contains(s)) {
			return true;
		}
		Double f = parse(s);
		if (f == null) {
			return false;
		}
		if (allowed.contains(String.valueOf(f))) {
			return true;
		}
		return f == Math.rint(f) && Math.abs(f) < 1e15 && allowed.contains(String.valueOf(f.longValue()));
	}

	private static Double parse(String s) {
		try {
			double f = Double.parseDouble(s.replace(',', '.'));
			return Double.isFinite(f) ? f : null;
		}
		catch (NumberFormatException ex) {
			return null;
		}
	}

	private Optional<PredictClient.Schema> schema() {
		PredictClient.Schema s = cache.get();
		if (s != null) {
			return Optional.of(s);
		}
		Optional<PredictClient.Schema> fetched = predictClient.schema()
			.filter(x -> x.kind() != null && !x.kind().isEmpty())
			.map(x -> new PredictClient.Schema(x.kind(), x.levels() == null ? Map.of() : x.levels(),
					x.derived() == null || x.derived().isEmpty() ? List.copyOf(DERIVED) : x.derived()));
		fetched.ifPresent(cache::set);
		return fetched;
	}

}
