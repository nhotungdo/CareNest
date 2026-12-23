package com.carenest.backend.service;

import com.carenest.backend.dto.request.ElderMonitoringOverrideRequest;
import com.carenest.backend.dto.request.HospitalMonitoringConfigRequest;
import com.carenest.backend.dto.response.MonitoringPolicyDto.ElderMonitoringConfigResponse;
import com.carenest.backend.dto.response.MonitoringPolicyDto.HospitalMonitoringConfig;
import com.carenest.backend.security.CustomUserDetails;
import java.util.List;

public interface HospitalMonitoringConfigService {
    List<HospitalMonitoringConfig> listHospitals(CustomUserDetails actor);

    HospitalMonitoringConfig getHospital(CustomUserDetails actor, String hospitalCode);

    HospitalMonitoringConfig upsertHospital(
            CustomUserDetails actor, String hospitalCode, HospitalMonitoringConfigRequest request);

    ElderMonitoringConfigResponse getEffectiveElderConfig(CustomUserDetails actor, String elderId);

    ElderMonitoringConfigResponse resolveElderConfigInternal(String elderId);

    ElderMonitoringConfigResponse updateElderOverride(
            CustomUserDetails actor, String elderId, ElderMonitoringOverrideRequest request);

    List<String> getGlobalSosKeywords();

    boolean isInQuietHours(ElderMonitoringConfigResponse config, java.time.LocalTime time);
}
