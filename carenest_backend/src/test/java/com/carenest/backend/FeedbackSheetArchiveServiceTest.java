package com.carenest.backend;

import com.carenest.backend.entity.Admin;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.FamilyMember;
import com.carenest.backend.entity.Feedback;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.enums.FeedbackSenderType;
import com.carenest.backend.enums.FeedbackStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.AdminRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.FamilyMemberRepository;
import com.carenest.backend.repository.FeedbackRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.repository.StaffRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.impl.FeedbackArchiveStorage;
import com.carenest.backend.service.impl.FeedbackServiceImpl;
import com.carenest.backend.service.impl.FeedbackSheetArchiveService;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FeedbackSheetArchiveServiceTest {

    @Test
    void deleteResolvedArchivesFullColumnsToDockerSheetBeforeDeletingAndPreservesPreviousRows() throws Exception {
        FeedbackRepository feedbackRepo = mock(FeedbackRepository.class);
        AdminRepository adminRepo = mock(AdminRepository.class);
        ManagerRepository managerRepo = mock(ManagerRepository.class);
        FamilyMemberRepository familyRepo = mock(FamilyMemberRepository.class);
        CaregiverRepository caregiverRepo = mock(CaregiverRepository.class);
        StaffRepository staffRepo = mock(StaffRepository.class);
        FeedbackArchiveStorage storage = mock(FeedbackArchiveStorage.class);

        AtomicReference<byte[]> storedSheet = new AtomicReference<>();
        when(storage.download(FeedbackSheetArchiveService.ARCHIVE_OBJECT_KEY)).thenAnswer(inv -> {
            byte[] current = storedSheet.get();
            if (current == null) {
                throw new ResourceNotFoundException("Not yet created");
            }
            return current;
        });
        when(storage.store(
                eq(FeedbackSheetArchiveService.ARCHIVE_OBJECT_KEY),
                eq(FeedbackSheetArchiveService.XLSX_CONTENT_TYPE),
                any(byte[].class)))
                .thenAnswer(inv -> {
                    storedSheet.set(inv.getArgument(2));
                    return FeedbackSheetArchiveService.ARCHIVE_OBJECT_KEY;
                });

        FeedbackSheetArchiveService archiveService = new FeedbackSheetArchiveService(storage);
        FeedbackServiceImpl service = new FeedbackServiceImpl(
                feedbackRepo, adminRepo, managerRepo, familyRepo, caregiverRepo, staffRepo);
        var setter = FeedbackServiceImpl.class.getDeclaredMethod(
                "setArchiveSheetService", FeedbackSheetArchiveService.class);
        setter.setAccessible(true);
        setter.invoke(service, archiveService);

        Admin admin = new Admin();
        admin.setId("admin-001");
        admin.setFullName("Nguyễn Quản Trị");
        when(adminRepo.findById("admin-001")).thenReturn(Optional.of(admin));

        Manager manager = new Manager();
        manager.setId("manager-001");
        manager.setFullName("Lê Thu Quản Lý");
        when(managerRepo.findById("manager-001")).thenReturn(Optional.of(manager));

        FamilyMember guardian = new FamilyMember();
        guardian.setId("family-001");
        guardian.setFullName("Nguyễn Quốc Hùng");
        when(familyRepo.findById("family-001")).thenReturn(Optional.of(guardian));

        Caregiver caregiver = new Caregiver();
        caregiver.setId("cg-001");
        caregiver.setFullName("Phạm Thị Hoa");
        when(caregiverRepo.findById("cg-001")).thenReturn(Optional.of(caregiver));

        Feedback fb1 = new Feedback();
        fb1.setId("fb-001");
        fb1.setCategory(FeedbackCategory.AI);
        fb1.setSenderType(FeedbackSenderType.FAMILY_MEMBER);
        fb1.setSenderId("family-001");
        fb1.setContent("Giọng AI đọc hơi nhanh vào buổi tối");
        fb1.setStatus(FeedbackStatus.NEW);
        when(feedbackRepo.findById("fb-001")).thenReturn(Optional.of(fb1));

        Feedback fb2 = new Feedback();
        fb2.setId("fb-002");
        fb2.setCategory(FeedbackCategory.CAREGIVER);
        fb2.setSenderType(FeedbackSenderType.CAREGIVER);
        fb2.setSenderId("cg-001");
        fb2.setContent("Cần hỗ trợ điều chỉnh lịch ca dịch vụ");
        fb2.setResolutionNote("Đã trao đổi với người chăm sóc");
        fb2.setStatus(FeedbackStatus.REVIEWED);
        when(feedbackRepo.findById("fb-002")).thenReturn(Optional.of(fb2));

        CustomUserDetails adminActor = new CustomUserDetails(
                "admin-001", "0901000111", UserRole.ADMIN, true, false, null, "Nguyễn Quản Trị");
        CustomUserDetails managerActor = new CustomUserDetails(
                "manager-001", "0903000333", UserRole.MANAGER, true, false, null, "Lê Thu Quản Lý");

        service.deleteResolved(adminActor, "fb-001");
        InOrder order = inOrder(storage, feedbackRepo);
        order.verify(storage).store(
                eq(FeedbackSheetArchiveService.ARCHIVE_OBJECT_KEY),
                eq(FeedbackSheetArchiveService.XLSX_CONTENT_TYPE),
                any(byte[].class));
        order.verify(feedbackRepo).delete(fb1);

        service.deleteResolved(managerActor, "fb-002");
        verify(feedbackRepo).delete(fb2);

        byte[] xlsxBytes = storedSheet.get();
        assertThat(xlsxBytes).isNotNull().isNotEmpty();

        String sheetXml = extractSheet1Xml(xlsxBytes);
        assertThat(sheetXml).contains(
                "ID",
                "Loại feedback",
                "ID người feedback",
                "Tên người feedback",
                "Chi tiết",
                "Tình trạng",
                "Người xử lý (Vai trò)");

        List<FeedbackSheetArchiveService.FeedbackArchiveRow> rows = archiveService.readRowsFromXlsx(xlsxBytes);
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).isEqualTo(new FeedbackSheetArchiveService.FeedbackArchiveRow(
                "fb-001",
                "AI/Hệ thống (AI)",
                "family-001",
                "Nguyễn Quốc Hùng",
                "Giọng AI đọc hơi nhanh vào buổi tối",
                "Đã xử lý",
                "Nguyễn Quản Trị (Admin)"));
        assertThat(rows.get(1)).isEqualTo(new FeedbackSheetArchiveService.FeedbackArchiveRow(
                "fb-002",
                "Dịch vụ (Người chăm sóc)",
                "cg-001",
                "Phạm Thị Hoa",
                "Cần hỗ trợ điều chỉnh lịch ca dịch vụ | Ghi chú xử lý: Đã trao đổi với người chăm sóc",
                "Đã xử lý",
                "Lê Thu Quản Lý (Manager)"));
    }

    @Test
    void deleteResolvedDoesNotDeleteFromDatabaseWhenDockerStorageFails() throws Exception {
        FeedbackRepository feedbackRepo = mock(FeedbackRepository.class);
        AdminRepository adminRepo = mock(AdminRepository.class);
        ManagerRepository managerRepo = mock(ManagerRepository.class);
        FamilyMemberRepository familyRepo = mock(FamilyMemberRepository.class);
        CaregiverRepository caregiverRepo = mock(CaregiverRepository.class);
        StaffRepository staffRepo = mock(StaffRepository.class);
        FeedbackArchiveStorage storage = mock(FeedbackArchiveStorage.class);

        when(storage.download(FeedbackSheetArchiveService.ARCHIVE_OBJECT_KEY))
                .thenThrow(new ResourceNotFoundException("Not found"));
        when(storage.store(any(), any(), any()))
                .thenThrow(new BadRequestException("Không thể kết nối máy chủ fake-gcs-server"));

        FeedbackSheetArchiveService archiveService = new FeedbackSheetArchiveService(storage);
        FeedbackServiceImpl service = new FeedbackServiceImpl(
                feedbackRepo, adminRepo, managerRepo, familyRepo, caregiverRepo, staffRepo);
        var setter = FeedbackServiceImpl.class.getDeclaredMethod(
                "setArchiveSheetService", FeedbackSheetArchiveService.class);
        setter.setAccessible(true);
        setter.invoke(service, archiveService);

        Feedback fb = new Feedback();
        fb.setId("fb-fail");
        fb.setCategory(FeedbackCategory.SYSTEM);
        fb.setSenderType(FeedbackSenderType.FAMILY_MEMBER);
        fb.setSenderId("family-001");
        fb.setContent("Lỗi thông báo");
        fb.setStatus(FeedbackStatus.NEW);
        when(feedbackRepo.findById("fb-fail")).thenReturn(Optional.of(fb));

        CustomUserDetails adminActor = new CustomUserDetails(
                "admin-001", "0901000111", UserRole.ADMIN, true, false, null, "Nguyễn Quản Trị");

        assertThatThrownBy(() -> service.deleteResolved(adminActor, "fb-fail"))
                .isInstanceOf(BadRequestException.class);
        verify(feedbackRepo, never()).delete(any());
    }

    private static String extractSheet1Xml(byte[] xlsxBytes) throws Exception {
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(xlsxBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if ("xl/worksheets/sheet1.xml".equals(entry.getName())) {
                    return new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError("Missing xl/worksheets/sheet1.xml");
    }
}
