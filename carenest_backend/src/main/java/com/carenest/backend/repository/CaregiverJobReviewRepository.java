package com.carenest.backend.repository;

import com.carenest.backend.entity.CaregiverJobReview;
import com.carenest.backend.entity.ServiceRequest;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CaregiverJobReviewRepository {
    public interface Totals {
        Long getTotal();
        Double getAverage();
    }

    private record ReviewRecord(byte stars, String comment, LocalDateTime reviewedAt,
            @JsonInclude(JsonInclude.Include.NON_NULL) LocalDateTime handledAt) {}

    private final ServiceRequestRepository requests;

    public Optional<CaregiverJobReview> findById(String bookingId) {
        if (bookingId == null) return Optional.empty();
        return requests.findById(bookingId).flatMap(this::extractReview);
    }

    public List<CaregiverJobReview> findAllById(Iterable<String> bookingIds) {
        if (bookingIds == null) return List.of();
        return requests.findAllById(bookingIds).stream()
                .map(this::extractReview)
                .flatMap(Optional::stream)
                .toList();
    }

    public boolean existsById(String bookingId) {
        return findById(bookingId).isPresent();
    }

    public Totals totals(String caregiverId) {
        List<CaregiverJobReview> all = findForCaregiver(caregiverId);
        long total = all.size();
        Double avg = total == 0 ? null : all.stream().mapToInt(CaregiverJobReview::getStars).average().orElse(0.0);
        return new Totals() {
            @Override public Long getTotal() { return total; }
            @Override public Double getAverage() { return avg; }
        };
    }

    public Page<CaregiverJobReview> reviews(String caregiverId, Pageable page) {
        return JsonPayloadCodec.toPage(findForCaregiver(caregiverId), page);
    }

    public CaregiverJobReview save(CaregiverJobReview entity) {
        String id = entity.getBookingId() != null
                ? entity.getBookingId()
                : (entity.getBooking() != null ? entity.getBooking().getId() : null);
        if (id != null) {
            if (entity.getReviewedAt() == null) entity.setReviewedAt(LocalDateTime.now());
            requests.findById(id).ifPresent(sr -> {
                sr.setReviewJson(JsonPayloadCodec.toJson(
                        new ReviewRecord(entity.getStars(), entity.getComment(), entity.getReviewedAt(), entity.getHandledAt())));
                requests.save(sr);
            });
        }
        return entity;
    }

    public CaregiverJobReview saveAndFlush(CaregiverJobReview entity) {
        CaregiverJobReview saved = save(entity);
        requests.flush();
        return saved;
    }

    private List<CaregiverJobReview> findForCaregiver(String caregiverId) {
        if (caregiverId == null) return List.of();
        return requests.findAll().stream()
                .filter(sr -> sr.getCaregiver() != null && caregiverId.equals(sr.getCaregiver().getId()))
                .map(this::extractReview)
                .flatMap(Optional::stream)
                .sorted(Comparator.comparing(
                        (CaregiverJobReview r) -> r.getReviewedAt() == null ? LocalDateTime.MIN : r.getReviewedAt()
                ).reversed().thenComparing(r -> r.getBookingId() == null ? "" : r.getBookingId(), Comparator.reverseOrder()))
                .toList();
    }

    public Optional<CaregiverJobReview> extractReview(ServiceRequest sr) {
        String json = sr.getReviewJson();
        if (json == null || json.isBlank()) return Optional.empty();
        ReviewRecord rec = JsonPayloadCodec.fromJson(json, ReviewRecord.class);
        CaregiverJobReview r = new CaregiverJobReview();
        r.setBookingId(sr.getId());
        r.setBooking(sr);
        r.setStars(rec.stars());
        r.setComment(rec.comment());
        r.setReviewedAt(rec.reviewedAt());
        r.setHandledAt(rec.handledAt());
        return Optional.of(r);
    }
}
