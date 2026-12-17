package com.carenest.backend.service;

import com.carenest.backend.dto.request.StaffAttendanceActionRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.StaffAttendanceResponse;
import com.carenest.backend.dto.response.StaffMyAttendanceResponse;
import com.carenest.backend.enums.AttendanceStatus;
import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDate;

public interface StaffAttendanceService {
    /** Tự động ghi nhận Check-in khi Staff đăng nhập vào hệ thống trực ca. */
    StaffAttendanceResponse recordLoginCheckIn(String staffId);

    /** Tự động ghi nhận Check-out khi Staff đăng xuất khỏi hệ thống. */
    StaffAttendanceResponse recordLogoutCheckOut(String staffId);

    /** Staff bấm Check-in vào ca trực thủ công. */
    StaffAttendanceResponse manualCheckIn(CustomUserDetails actor, StaffAttendanceActionRequest request);

    /** Staff bấm Check-out kết thúc ca trực thủ công. */
    StaffAttendanceResponse manualCheckOut(CustomUserDetails actor, StaffAttendanceActionRequest request);

    /** Lấy trạng thái Check-in hiện tại và lịch sử vào/ra hôm nay của Staff đang đăng nhập. */
    StaffMyAttendanceResponse getMyCurrent(CustomUserDetails actor);

    /** Manager / Admin xem toàn bộ lịch sử giờ đăng nhập (Check-in) và đăng xuất (Check-out) của Staff. */
    PageResponse<StaffAttendanceResponse> list(
            LocalDate date,
            LocalDate fromDate,
            LocalDate toDate,
            String staffId,
            AttendanceStatus status,
            int page,
            int size);
}
