package com.carenest.backend.repository;

import com.carenest.backend.entity.DeviceRequest;
import com.carenest.backend.entity.Feedback;
import com.carenest.backend.enums.DeviceRequestStatus;
import com.carenest.backend.enums.DeviceRequestType;
import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.enums.FeedbackSenderType;
import com.carenest.backend.enums.FeedbackStatus;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class DeviceRequestRepository {
    private record DeviceReqMeta(
            String elderId,
            String familyMemberId,
            DeviceRequestType deviceType,
            String issueSummary,
            String contactPhone,
            String elderAddress) {}

    private final FeedbackRepository feedbacks;
    private final ElderRepository elders;
    private final FamilyMemberRepository families;

    public Page<DeviceRequest> findAllByOrderByCreatedAtDesc(Pageable page) {
        List<DeviceRequest> list = feedbacks.findAll().stream()
                .filter(f -> f.getCategory() == FeedbackCategory.DEVICE_REQUEST)
                .map(this::toDeviceRequest)
                .sorted(Comparator.comparing(
                        (DeviceRequest d) -> d.getCreatedAt() == null ? LocalDateTime.MIN : d.getCreatedAt()
                ).reversed())
                .toList();
        return JsonPayloadCodec.toPage(list, page);
    }

    public Page<DeviceRequest> findByFamilyMember_IdOrderByCreatedAtDesc(String familyMemberId, Pageable page) {
        List<DeviceRequest> list = feedbacks.findAll().stream()
                .filter(f -> f.getCategory() == FeedbackCategory.DEVICE_REQUEST
                        && familyMemberId != null && familyMemberId.equals(f.getSenderId()))
                .map(this::toDeviceRequest)
                .sorted(Comparator.comparing(
                        (DeviceRequest d) -> d.getCreatedAt() == null ? LocalDateTime.MIN : d.getCreatedAt()
                ).reversed())
                .toList();
        return JsonPayloadCodec.toPage(list, page);
    }

    public Page<DeviceRequest> findByElder_IdOrderByCreatedAtDesc(String elderId, Pageable page) {
        List<DeviceRequest> list = feedbacks.findAll().stream()
                .filter(f -> f.getCategory() == FeedbackCategory.DEVICE_REQUEST)
                .map(this::toDeviceRequest)
                .filter(d -> elderId != null
                        && d.getElder() != null
                        && elderId.equals(d.getElder().getId()))
                .sorted(Comparator.comparing(
                        (DeviceRequest d) -> d.getCreatedAt() == null ? LocalDateTime.MIN : d.getCreatedAt()
                ).reversed())
                .toList();
        return JsonPayloadCodec.toPage(list, page);
    }

    public Optional<DeviceRequest> findById(String id) {
        if (id == null) return Optional.empty();
        return feedbacks.findById(id)
                .filter(f -> f.getCategory() == FeedbackCategory.DEVICE_REQUEST)
                .map(this::toDeviceRequest);
    }

    public DeviceRequest save(DeviceRequest entity) {
        Feedback fb = entity.getId() != null ? feedbacks.findById(entity.getId()).orElseGet(Feedback::new) : new Feedback();
        fb.setCategory(FeedbackCategory.DEVICE_REQUEST);
        if (entity.getFamilyMember() != null) {
            fb.setSenderType(FeedbackSenderType.FAMILY_MEMBER);
            fb.setSenderId(entity.getFamilyMember().getId());
        } else if (entity.getElder() != null) {
            fb.setSenderType(FeedbackSenderType.ELDER);
            fb.setSenderId(entity.getElder().getId());
        } else {
            fb.setSenderType(FeedbackSenderType.FAMILY_MEMBER);
            fb.setSenderId(UUID.randomUUID().toString());
        }
        fb.setContent(entity.getDescription() != null ? entity.getDescription() : "");
        fb.setStatus(entity.getStatus() == DeviceRequestStatus.RESOLVED ? FeedbackStatus.RESOLVED : FeedbackStatus.NEW);
        fb.setHandledByAdmin(entity.getHandledByAdmin());
        fb.setResolvedAt(entity.getResolvedAt());
        fb.setMetadataJson(JsonPayloadCodec.toJson(new DeviceReqMeta(
                entity.getElder() != null ? entity.getElder().getId() : null,
                entity.getFamilyMember() != null ? entity.getFamilyMember().getId() : null,
                entity.getDeviceType(),
                entity.getIssueSummary(),
                entity.getContactPhone(),
                entity.getElderAddress())));
        Feedback saved = feedbacks.save(fb);
        entity.setId(saved.getId());
        if (entity.getCreatedAt() == null) entity.setCreatedAt(saved.getCreatedAt() != null ? saved.getCreatedAt() : LocalDateTime.now());
        return entity;
    }

    public void delete(DeviceRequest entity) {
        if (entity != null && entity.getId() != null) {
            feedbacks.deleteById(entity.getId());
        }
    }

    public void deleteById(String id) {
        feedbacks.deleteById(id);
    }

    private DeviceRequest toDeviceRequest(Feedback fb) {
        DeviceRequest d = new DeviceRequest();
        d.setId(fb.getId());
        d.setDescription(fb.getContent());
        d.setStatus(fb.getStatus() == FeedbackStatus.RESOLVED ? DeviceRequestStatus.RESOLVED : DeviceRequestStatus.PENDING);
        d.setHandledByAdmin(fb.getHandledByAdmin());
        d.setCreatedAt(fb.getCreatedAt());
        d.setResolvedAt(fb.getResolvedAt());
        if (fb.getMetadataJson() != null && !fb.getMetadataJson().isBlank()) {
            DeviceReqMeta meta = JsonPayloadCodec.fromJson(fb.getMetadataJson(), DeviceReqMeta.class);
            d.setDeviceType(meta.deviceType() != null ? meta.deviceType() : DeviceRequestType.SMARTWATCH);
            d.setIssueSummary(meta.issueSummary());
            d.setContactPhone(meta.contactPhone());
            d.setElderAddress(meta.elderAddress());
            if (meta.elderId() != null) elders.findById(meta.elderId()).ifPresent(d::setElder);
            if (meta.familyMemberId() != null) families.findById(meta.familyMemberId()).ifPresent(d::setFamilyMember);
        }
        return d;
    }
}
