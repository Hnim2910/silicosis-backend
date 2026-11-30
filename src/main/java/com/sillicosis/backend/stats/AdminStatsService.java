package com.sillicosis.backend.stats;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sillicosis.backend.stats.AdminStatsResponse.Accounts;
import com.sillicosis.backend.stats.AdminStatsResponse.Day;
import com.sillicosis.backend.stats.AdminStatsResponse.Hour;
import com.sillicosis.backend.stats.AdminStatsResponse.Predictions;
import com.sillicosis.backend.stats.AdminStatsResponse.Success;

import lombok.RequiredArgsConstructor;

/**
 * Thống kê cho quản trị viên, tính bằng SQL tổng hợp. Chỉ đọc cột tài khoản, trạng thái / thời gian của lượt chẩn đoán
 * và thời điểm cấp refresh token; không đọc điểm, nhãn, lâm sàng hay ảnh.
 * <p>
 * "Hoạt động" theo giờ: mỗi lần đăng nhập, đăng ký hoặc làm mới phiên (khoảng 15 phút một lần khi đang dùng) sinh một
 * refresh token, nên người đang dùng ứng dụng trong một khung giờ có ít nhất một token trong khung đó. Một người có
 * nhiều token trong cùng khung giờ của cùng ngày chỉ tính một lần; kết quả chia cho số ngày của cửa sổ.
 */
@Service
@RequiredArgsConstructor
public class AdminStatsService {

	/** Ngày và khung giờ tính theo giờ Việt Nam. */
	static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

	static final int WINDOW_DAYS = 30;

	static final int DAILY_DAYS = 7;

	private final JdbcClient jdbc;

	private final Clock clock;

	@Transactional(readOnly = true)
	public AdminStatsResponse stats() {
		Instant now = clock.instant();
		Timestamp since = Timestamp.from(now.minus(Duration.ofDays(WINDOW_DAYS)));
		String zone = ZONE.getId();

		Accounts accounts = jdbc.sql("""
				SELECT count(*) AS total, count(*) FILTER (WHERE created_at >= :since) AS recent
				FROM users WHERE deleted_at IS NULL""")
			.param("since", since)
			.query((rs, i) -> new Accounts(rs.getLong("total"), rs.getLong("recent")))
			.single();

		Predictions predictions = jdbc.sql("""
				SELECT count(*) AS total, count(*) FILTER (WHERE created_at >= :since) AS recent
				FROM predictions WHERE deleted_at IS NULL""")
			.param("since", since)
			.query((rs, i) -> new Predictions(rs.getLong("total"), rs.getLong("recent")))
			.single();

		AdminStatsResponse.Duration duration = jdbc.sql("""
				SELECT count(*) AS measured,
				       percentile_cont(0.5) WITHIN GROUP (ORDER BY duration_ms) AS median,
				       percentile_cont(0.95) WITHIN GROUP (ORDER BY duration_ms) AS p95,
				       percentile_cont(0.5) WITHIN GROUP (ORDER BY duration_ms)
				           FILTER (WHERE image_storage_key IS NOT NULL) AS with_image,
				       percentile_cont(0.5) WITHIN GROUP (ORDER BY duration_ms)
				           FILTER (WHERE image_storage_key IS NULL) AS without_image
				FROM predictions
				WHERE deleted_at IS NULL AND duration_ms IS NOT NULL AND created_at >= :since""")
			.param("since", since)
			.query((rs, i) -> new AdminStatsResponse.Duration(rs.getLong("measured"), round(rs.getObject("median")),
					round(rs.getObject("p95")), round(rs.getObject("with_image")),
					round(rs.getObject("without_image"))))
			.single();

		Success success = jdbc.sql("""
				SELECT count(*) AS total,
				       count(*) FILTER (WHERE status = 'SUCCESS') AS succeeded,
				       count(*) FILTER (WHERE status = 'FAILED') AS failed
				FROM predictions WHERE deleted_at IS NULL AND created_at >= :since""")
			.param("since", since)
			.query((rs, i) -> new Success(rs.getLong("total"), rs.getLong("succeeded"), rs.getLong("failed")))
			.single();

		LocalDate today = LocalDate.ofInstant(now, ZONE);
		LocalDate firstDay = today.minusDays(DAILY_DAYS - 1);
		Map<LocalDate, long[]> perDay = new HashMap<>();
		jdbc.sql("""
				SELECT (created_at AT TIME ZONE :zone)::date AS day,
				       count(*) FILTER (WHERE status = 'SUCCESS') AS succeeded,
				       count(*) FILTER (WHERE status = 'FAILED') AS failed
				FROM predictions
				WHERE deleted_at IS NULL AND created_at >= :from
				GROUP BY 1""")
			.param("zone", zone)
			.param("from", Timestamp.from(firstDay.atStartOfDay(ZONE).toInstant()))
			.query(rs -> {
				perDay.put(rs.getObject("day", LocalDate.class),
						new long[] { rs.getLong("succeeded"), rs.getLong("failed") });
			});
		List<Day> daily = new ArrayList<>(DAILY_DAYS);
		for (LocalDate d = firstDay; !d.isAfter(today); d = d.plusDays(1)) {
			long[] c = perDay.getOrDefault(d, new long[2]);
			daily.add(new Day(d, c[0], c[1]));
		}

		long[] active = new long[24];
		jdbc.sql("""
				SELECT hour, count(*) AS n FROM (
				    SELECT DISTINCT t.user_id,
				           (t.created_at AT TIME ZONE :zone)::date AS day,
				           extract(hour FROM t.created_at AT TIME ZONE :zone)::int AS hour
				    FROM refresh_tokens t JOIN users u ON u.id = t.user_id
				    WHERE u.deleted_at IS NULL AND t.created_at >= :since) s
				GROUP BY hour""")
			.param("zone", zone)
			.param("since", since)
			.query(rs -> {
				active[rs.getInt("hour")] = rs.getLong("n");
			});
		long[] created = new long[24];
		jdbc.sql("""
				SELECT extract(hour FROM created_at AT TIME ZONE :zone)::int AS hour, count(*) AS n
				FROM predictions WHERE deleted_at IS NULL AND created_at >= :since
				GROUP BY 1""")
			.param("zone", zone)
			.param("since", since)
			.query(rs -> {
				created[rs.getInt("hour")] = rs.getLong("n");
			});
		List<Hour> hourly = new ArrayList<>(24);
		for (int h = 0; h < 24; h++) {
			hourly.add(new Hour(h, average(active[h]), average(created[h])));
		}

		return new AdminStatsResponse(now, WINDOW_DAYS, accounts, predictions, duration, success, daily, hourly);
	}

	/** Trung bình mỗi ngày trong cửa sổ, làm tròn 2 chữ số. */
	private static double average(long count) {
		return Math.round(count * 100.0 / WINDOW_DAYS) / 100.0;
	}

	private static Long round(Object value) {
		return value == null ? null : Math.round(((Number) value).doubleValue());
	}

}
