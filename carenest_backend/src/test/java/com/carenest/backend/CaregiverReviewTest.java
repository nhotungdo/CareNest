package com.carenest.backend;

import com.carenest.backend.dto.LocationPoint;
import com.carenest.backend.dto.request.CaregiverProfileRequest;
import com.carenest.backend.dto.request.CaregiverWorkAreaRequest;
import com.carenest.backend.service.impl.CareLocationStore;
import com.carenest.backend.dto.request.CaregiverReviewRequest;
import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.Manager;
import com.carenest.backend.enums.CaregiverDocType;
import com.carenest.backend.enums.CaregiverSpecialtyGroup;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.CaregiverDocRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ManagerRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.impl.CaregiverDocumentStorage;
import com.carenest.backend.service.impl.CaregiverProfileServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CaregiverReviewTest {
    @Test
    void rejectedProfileCanBeResubmittedAndAnOldDecisionCannotOverwriteIt() {
        var caregivers = mock(CaregiverRepository.class);
        var docs = mock(CaregiverDocRepository.class);
        var managers = mock(ManagerRepository.class);
        var mapper = new ObjectMapper();
        var storage = mock(CaregiverDocumentStorage.class);
        var careLocations = mock(CareLocationStore.class);
        var service = new CaregiverProfileServiceImpl(caregivers, docs, managers, mapper, storage, careLocations);
        var caregiver = new Caregiver();
        caregiver.setId("caregiver");
        caregiver.setExperienceYears(2);
        caregiver.setSkills(mapper.valueToTree(List.of("Personal care")));
        var original = LocalDateTime.of(2025, 1, 1, 0, 0);
        caregiver.setSubmittedAt(original);
        when(caregivers.findForUpdate("caregiver")).thenReturn(Optional.of(caregiver));
        when(caregivers.findById("caregiver")).thenReturn(Optional.of(caregiver));
        when(docs.uploadedTypes("caregiver")).thenReturn(List.of(CaregiverDocType.values()));
        var manager = new Manager();
        when(managers.getReferenceById("manager")).thenReturn(manager);
        var reviewer = new CustomUserDetails("manager", "manager@example.test", UserRole.MANAGER, true, false, null);
        var owner = new CustomUserDetails("caregiver", "000", UserRole.CAREGIVER, true, false, null);

        assertThatThrownBy(() -> service.review(reviewer, "caregiver",
                new CaregiverReviewRequest(RecruitmentStatus.REJECTED, original, " ")))
                .isInstanceOf(BadRequestException.class);
        var rejection = service.review(reviewer, "caregiver",
                new CaregiverReviewRequest(RecruitmentStatus.REJECTED, original, " Replace the CV "));
        assertThat(rejection.rejectionReason()).isEqualTo("Replace the CV");
        assertThat(rejection.recruitmentStatus()).isEqualTo(RecruitmentStatus.REJECTED);

        assertThatThrownBy(() -> service.submit(owner, null)).isInstanceOf(BadRequestException.class);
        var point = new LocationPoint(10.77, 106.69);
        var address = "12 Lê Lợi, Phường Bến Thành, Thành phố Hồ Chí Minh";
        when(careLocations.read(CareLocationStore.CAREGIVER_WORK, "caregiver", address)).thenReturn(point);
        var request = new CaregiverProfileRequest("Caregiver", null, 2,
                List.of("Personal care"), null, " Phường Bến Thành, Thành phố Hồ Chí Minh ",
                List.of(CaregiverSpecialtyGroup.PERSONAL_CARE, CaregiverSpecialtyGroup.DAILY_LIVING), "12 Lê Lợi", point);
        var resubmission = service.submit(owner, request);
        verify(careLocations).save(CareLocationStore.CAREGIVER_WORK, "caregiver", address, point);
        assertThat(resubmission.workAddressDetail()).isEqualTo("12 Lê Lợi");
        assertThat(resubmission.workPoint()).isEqualTo(point);
        assertThatThrownBy(() -> service.save(owner, request)).isInstanceOf(ConflictException.class);
        assertThat(resubmission.recruitmentStatus()).isEqualTo(RecruitmentStatus.PENDING);
        assertThatThrownBy(() -> service.updateWorkArea(owner, new CaregiverWorkAreaRequest("Ward, City", null, null)))
                .isInstanceOf(ConflictException.class);
        assertThat(service.read(reviewer, "caregiver").preferredWorkArea())
                .isEqualTo("Phường Bến Thành, Thành phố Hồ Chí Minh");
        assertThat(resubmission.submittedAt()).isNotEqualTo(original);
        assertThatThrownBy(() -> service.review(reviewer, "caregiver",
                new CaregiverReviewRequest(RecruitmentStatus.APPROVED, original, null)))
                .isInstanceOf(ConflictException.class);
        var approval = service.review(reviewer, "caregiver",
                new CaregiverReviewRequest(RecruitmentStatus.APPROVED, resubmission.submittedAt(), null));
        assertThat(approval.specialtyGroups()).isEqualTo(new ObjectMapper().valueToTree(
                List.of("PERSONAL_CARE", "DAILY_LIVING")));
        assertThat(approval.recruitmentStatus()).isEqualTo(RecruitmentStatus.APPROVED);
        assertThat(caregiver.getApprovedByManager()).isSameAs(manager);

        assertThatThrownBy(() -> service.updateWorkArea(reviewer, new CaregiverWorkAreaRequest("Ward, City", null, null)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> service.updateWorkArea(owner, new CaregiverWorkAreaRequest("Ward", null, null)))
                .isInstanceOf(BadRequestException.class);
        var updated = service.updateWorkArea(owner, new CaregiverWorkAreaRequest(" New ward, New city ", null, null));
        assertThat(updated.preferredWorkArea()).isEqualTo("New ward, New city");
        assertThat(caregiver.getRegistrationWorkAddress()).isEqualTo(updated.preferredWorkArea());
        assertThat(updated.recruitmentStatus()).isEqualTo(RecruitmentStatus.APPROVED);
        assertThat(updated.reviewedAt()).isEqualTo(approval.reviewedAt());

        var newPoint = new LocationPoint(10.78, 106.70);
        var newAddress = "20 Main Street, New ward, New city";
        when(careLocations.read(CareLocationStore.CAREGIVER_WORK, "caregiver", newAddress)).thenReturn(newPoint);
        assertThatThrownBy(() -> service.updateWorkArea(owner,
                new CaregiverWorkAreaRequest("New ward, New city", "20 Main Street", null)))
                .isInstanceOf(BadRequestException.class);
        var relocated = service.updateWorkArea(owner,
                new CaregiverWorkAreaRequest("New ward, New city", " 20 Main Street ", newPoint));
        verify(careLocations).save(CareLocationStore.CAREGIVER_WORK, "caregiver", newAddress, newPoint);
        assertThat(caregiver.getRegistrationWorkAddress()).isEqualTo(newAddress);
        assertThat(relocated.workAddressDetail()).isEqualTo("20 Main Street");
        assertThat(relocated.workPoint()).isEqualTo(newPoint);
        assertThat(relocated.recruitmentStatus()).isEqualTo(RecruitmentStatus.APPROVED);
    }
}
