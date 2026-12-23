package com.carenest.backend.service;

import com.carenest.backend.dto.request.StaffAttendanceActionRequest;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.dto.response.StaffAttendanceResponse;
import com.carenest.backend.dto.response.StaffMyAttendanceResponse;
import com.carenest.backend.enums.AttendanceStatus;
import com.carenest.backend.security.CustomUserDetails;
import java.time.LocalDate;
import java.util.Set;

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

    /** Kiểm tra Staff có đang trong khung giờ ca trực được giao (shiftStart..shiftEnd) hay không. */
    boolean hasActiveShiftNow(String staffId);

    /** Chặn Staff thao tác nếu không đang trong khung giờ ca trực được giao (403). */
    void requireActiveShiftNow(CustomUserDetails actor);

    /** Chặn Staff thao tác nếu không trong ca trực hoặc người cao tuổi không thuộc ca được giao (403). */
    void requireActiveShiftForElder(CustomUserDetails actor, String elderId);

    /** Lấy danh sách ID người cao tuổi thuộc ca trực đang hoạt động (shiftStart..shiftEnd) của Staff. */
    Set<String> getActiveShiftElderIds(String staffId);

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
