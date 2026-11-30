package com.sillicosis.backend.user.dto;

import java.time.Instant;
import java.util.UUID;

import com.sillicosis.backend.user.Role;
import com.sillicosis.backend.user.User;

/**
 * Tài khoản như quản trị viên thấy: chỉ thông tin tài khoản, không ngày sinh, giới tính hay tiểu sử (dữ liệu y tế
 * thuộc về người dùng). {@code lockedUntil}: đang khoá tạm do đăng nhập sai (null nếu không khoá).
 */
public record AccountResponse(UUID id, String code, String email, String phone, String fullName, Role role,
		boolean enabled, Instant lockedUntil, Instant createdAt, Instant lastLoginAt) {

	public static AccountResponse from(User u, Instant now) {
		return new AccountResponse(u.getId(), u.getCode(), u.getEmail(), u.getPhone(), u.getFullName(), u.getRole(),
				u.isEnabled(), u.isLockedAt(now) ? u.getLockedUntil() : null, u.getCreatedAt(), u.getLastLoginAt());
	}

	@Override
	public String toString() {
		return "AccountResponse[id=" + id + "]";
	}

}
