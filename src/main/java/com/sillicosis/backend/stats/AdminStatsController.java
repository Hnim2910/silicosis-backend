package com.sillicosis.backend.stats;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/** Thống kê cho trang Tổng quan của quản trị viên — chỉ ADMIN. */
@RestController
@RequestMapping("/api/admin/stats")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Thống kê (ADMIN)")
@SecurityRequirement(name = "bearerAuth")
public class AdminStatsController {

	private final AdminStatsService adminStatsService;

	@GetMapping
	@Operation(summary = "Số liệu tổng hợp: tài khoản, lượt chẩn đoán, thời gian chạy mô hình, tỉ lệ thành công,"
			+ " lượt theo 7 ngày và hoạt động theo 24 khung giờ (trung bình 30 ngày, giờ Việt Nam). Không có dữ liệu y tế")
	public AdminStatsResponse stats() {
		return adminStatsService.stats();
	}

}
