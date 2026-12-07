package com.carenest.backend;

import com.carenest.backend.dto.request.ReminderRequest;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.repository.ElderRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.security.UserDataAccess;
import com.carenest.backend.service.impl.CameraServiceImpl;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MapperAndServiceTest {
    private static final String ACCOUNT = "96c79a18-9ced-4a6f-8826-d45a923dcfac";
    private static final String ELDER = "ff1ebae2-935a-46ae-89eb-1918ac0868a4";

    @Test
    void staffMustHaveAnAssignmentAndAdminHasNoGlobalElderAccess() {
        var elders = mock(ElderRepository.class);
        var access = new UserDataAccess(elders);
        assertThatThrownBy(() -> access.requireElderAccess(actor(UserRole.ADMIN), ELDER))
                .isInstanceOf(ForbiddenException.class);
        verifyNoInteractions(elders);
        assertThatThrownBy(() -> access.requireElderAccess(actor(UserRole.STAFF), ELDER))
                .isInstanceOf(ForbiddenException.class);
        when(elders.existsByIdAndAssignedStaff_Id(ELDER, ACCOUNT)).thenReturn(true);
        access.requireElderAccess(actor(UserRole.STAFF), ELDER);
    }

    @Test
    void reminderTimeUsesStrictHoursAndMinutesAndCameraRemainsUnimplemented() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertThat(validator.validate(new ReminderRequest(ELDER, ACCOUNT, "Reminder", "Prompt", "08:00")))
                    .isEmpty();
            assertThat(validator.validate(new ReminderRequest(ELDER, ACCOUNT, "Reminder", "Prompt", "24:00")))
                    .extracting(v -> v.getPropertyPath().toString()).containsExactly("remindTime");
        }
        assertThatThrownBy(() -> new CameraServiceImpl().get(actor(UserRole.STAFF), ELDER))
                .isInstanceOf(NotImplementedException.class);
    }

    private CustomUserDetails actor(UserRole role) {
        return new CustomUserDetails(ACCOUNT, "test", role, true, false, null);
    }
}
