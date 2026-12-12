package com.carenest.backend;

import com.carenest.backend.entity.Caregiver;
import com.carenest.backend.entity.CatalogService;
import com.carenest.backend.enums.AccountStatus;
import com.carenest.backend.enums.CaregiverDesiredJob;
import com.carenest.backend.enums.CaregiverSpecialtyGroup;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.repository.CaregiverAvailabilityRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.CatalogServiceRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.CaregiverWorkSettingsService.JobsInput;
import com.carenest.backend.service.CaregiverWorkSettingsService.PreferredService;
import com.carenest.backend.service.impl.CaregiverSchedule;
import com.carenest.backend.service.impl.CaregiverWorkSettingsServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CaregiverWorkPreferencesTest {
    @Test
    void savesDynamicCatalogChoicesAndRestoresRetiredSelections() {
        var mapper = new ObjectMapper();
        var caregivers = mock(CaregiverRepository.class);
        var catalog = mock(CatalogServiceRepository.class);
        var settings = new CaregiverWorkSettingsServiceImpl(caregivers,
                mock(CaregiverAvailabilityRepository.class), mapper, mock(CaregiverSchedule.class), catalog);
        var actor = new CustomUserDetails("caregiver", "000", UserRole.CAREGIVER, true, false, null);
        var caregiver = new Caregiver();
        caregiver.setAccountStatus(AccountStatus.ACTIVE);
        caregiver.setRecruitmentStatus(RecruitmentStatus.APPROVED);
        caregiver.setSpecialtyGroups(mapper.valueToTree(List.of("PERSONAL_CARE")));
        caregiver.setDesiredJobs(mapper.valueToTree(List.of("MEAL_ASSISTANCE")));
        when(caregivers.findById(actor.id())).thenReturn(Optional.of(caregiver));
        when(caregivers.findForUpdate(actor.id())).thenReturn(Optional.of(caregiver));

        var meal = service("DEMO_MEAL", "Hỗ trợ ăn uống", CaregiverSpecialtyGroup.PERSONAL_CARE);
        meal.setPreferredJob(CaregiverDesiredJob.MEAL_ASSISTANCE);
        var laundry = service("LAUNDRY", "Hỗ trợ giặt giũ", CaregiverSpecialtyGroup.DAILY_LIVING);
        when(catalog.findAllByOrderByNameAscCodeAsc()).thenReturn(List.of(meal, laundry));

        assertThat(settings.jobs(actor).desiredJobs()).containsExactly("DEMO_MEAL");
        assertThat(settings.saveJobs(actor, new JobsInput(List.of("DEMO_MEAL", "LAUNDRY"))).desiredJobs())
                .containsExactly("DEMO_MEAL", "LAUNDRY");
        assertThat(caregiver.getDesiredJobs()).isEqualTo(mapper.valueToTree(List.of("MEAL_ASSISTANCE", "LAUNDRY")));
        laundry.setActive(false);
        var cleared = settings.saveJobs(actor, new JobsInput(List.of()));
        assertThat(cleared.desiredJobs()).isEmpty();
        assertThat(cleared.services()).extracting(PreferredService::code).containsExactly("DEMO_MEAL");

        laundry.setName("Hỗ trợ giặt và phơi quần áo");
        laundry.setActive(true);
        assertThat(settings.jobs(actor).desiredJobs()).containsExactly("LAUNDRY");
        assertThat(settings.jobs(actor).services()).extracting(PreferredService::name)
                .contains("Hỗ trợ giặt và phơi quần áo");
        assertThatThrownBy(() -> settings.saveJobs(actor, new JobsInput(List.of("UNKNOWN"))))
                .isInstanceOf(BadRequestException.class);
    }

    private CatalogService service(String code, String name, CaregiverSpecialtyGroup group) {
        var service = new CatalogService();
        service.setCode(code);
        service.setName(name);
        service.setServiceGroup(group);
        service.setActive(true);
        return service;
    }
}
