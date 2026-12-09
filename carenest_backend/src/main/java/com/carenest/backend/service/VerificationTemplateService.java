package com.carenest.backend.service;

import com.carenest.backend.dto.request.ReorderTemplateRequest;
import com.carenest.backend.dto.request.VerificationTemplateRequest;
import com.carenest.backend.dto.response.VerificationTemplateResponse;
import com.carenest.backend.enums.AlertTriggerSource;
import com.carenest.backend.security.CustomUserDetails;
import java.util.List;

public interface VerificationTemplateService {
    List<VerificationTemplateResponse> list(AlertTriggerSource triggerSource, Boolean activeOnly);
    VerificationTemplateResponse create(CustomUserDetails actor, VerificationTemplateRequest request);
    VerificationTemplateResponse update(String id, VerificationTemplateRequest request);
    VerificationTemplateResponse reorder(String id, ReorderTemplateRequest request);
    VerificationTemplateResponse toggleActive(String id);
    void delete(String id);
}
