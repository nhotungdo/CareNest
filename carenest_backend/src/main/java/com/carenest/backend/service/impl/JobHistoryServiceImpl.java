package com.carenest.backend.service.impl;

import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.CaregiverJobReview;
import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.RecruitmentStatus;
import com.carenest.backend.enums.ServiceRequestStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.BadRequestException;
import com.carenest.backend.exception.ConflictException;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.ResourceNotFoundException;
import com.carenest.backend.repository.CaregiverJobReviewRepository;
import com.carenest.backend.repository.CaregiverRepository;
import com.carenest.backend.repository.ServiceRequestRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.JobHistoryService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobHistoryServiceImpl implements JobHistoryService {
    private final ServiceRequestRepository requests;
    private final CaregiverJobReviewRepository ratings;
    private final CaregiverRepository caregivers;

    @Override
    public BookingReview bookingReview(CustomUserDetails actor, String bookingId) {
        var role = requireParticipant(actor);
        if (!isCustomer(role)) {
            throw new ForbiddenException();
        }
        (role == UserRole.ELDER
                ? requests.findByIdAndElder_Id(bookingId, actor.id())
                : requests.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id(bookingId, actor.id(), actor.id()))
                .orElseThrow(ResourceNotFoundException::new);
        return new BookingReview(ratings.findById(bookingId).map(this::review).orElse(null));
    }

    @Override
    public PageResponse<HistoryItem> history(CustomUserDetails actor, int page, int size) {
        var role = requireParticipant(actor);
        var time = now();
        var terminal = EnumSet.of(ServiceRequestStatus.COMPLETED, ServiceRequestStatus.CANCELLED,
                ServiceRequestStatus.NOT_PERFORMED);
        var results = role == UserRole.ELDER
                ? requests.findElderJobHistory(actor.id(), terminal, time, PageRequest.of(page, size))
                : requests.jobHistory(actor.id(), role == UserRole.FAMILY_MEMBER,
                        terminal, time, PageRequest.of(page, size));
        Map<String, CaregiverJobReview> reviews = isCustomer(role)
                ? ratings.findAllById(results.stream().map(ServiceRequest::getId).toList()).stream()
                        .collect(Collectors.toMap(CaregiverJobReview::getBookingId, Function.identity()))
                : Map.of();
        return PageResponse.from(results.map(request -> historyItem(request, role, reviews.get(request.getId()), time)));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Review rate(CustomUserDetails actor, String bookingId, ReviewInput input) {
        var role = requireParticipant(actor);
        if (!isCustomer(role)) {
            throw new ForbiddenException();
        }
        ServiceRequest request;
        if (role == UserRole.ELDER) {
            request = requests.findElderDraftForUpdate(bookingId, actor.id())
                    .orElseThrow(ResourceNotFoundException::new);
        } else {
            request = requests.findFamilyDraftForUpdate(bookingId, actor.id())
                    .orElseThrow(ResourceNotFoundException::new);
            requests.findByIdAndFamilyMember_IdAndElder_FamilyMember_Id(bookingId, actor.id(), actor.id())
                    .orElseThrow(ResourceNotFoundException::new);
        }
        if (!request.isReviewable()) {
            throw new ConflictException("Chỉ đánh giá được khi ca đã check-out và có báo cáo chăm sóc.");
        }
        var stars = input.stars();
        if (stars == null || stars.stripTrailingZeros().scale() > 0
                || stars.compareTo(BigDecimal.ONE) < 0 || stars.compareTo(BigDecimal.valueOf(5)) > 0) {
            throw new BadRequestException("Số sao phải là số nguyên từ 1 đến 5.");
        }
        if (ratings.existsById(bookingId)) {
            throw new ConflictException("Ca chăm sóc này đã được đánh giá.");
        }
        var rating = new CaregiverJobReview();
        rating.setBookingId(bookingId);
        rating.setStars(stars.byteValueExact());
        rating.setComment(input.comment() == null || input.comment().isBlank() ? null : input.comment().strip());
        rating.setReviewedAt(now());
        return review(ratings.save(rating));
    }

    @Override
    public Reviews reviews(CustomUserDetails actor, String caregiverId, int page, int size) {
        if (!isCustomer(requireParticipant(actor))) {
            throw new ForbiddenException();
        }
        var caregiver = caregivers.findById(caregiverId).orElseThrow(ResourceNotFoundException::new);
        if (caregiver.getRecruitmentStatus() != RecruitmentStatus.APPROVED) {
            throw new ResourceNotFoundException();
        }
        var totals = ratings.totals(caregiverId);
        var average = totals.getAverage() == null ? null
                : BigDecimal.valueOf(totals.getAverage()).setScale(1, RoundingMode.HALF_UP);
        var results = ratings.reviews(caregiverId, PageRequest.of(page, size)).map(this::starsOnly);
        return new Reviews(caregiver.getFullName(), average, totals.getTotal(), PageResponse.from(results));
    }

    @Override
    public PageResponse<ManagedReview> managedReviews(CustomUserDetails actor, boolean needsReview, int page, int size) {
        requireManager(actor);
        return PageResponse.from(requests.findManagedReviewedBookings(actor.id(), needsReview, PageRequest.of(page, size))
                .map(request -> {
                    var rating = ratings.extractReview(request).orElseThrow();
                    var caregiver = request.getCaregiver();
                    return new ManagedReview(request.getId(), request.getServiceName(), caregiver.getFullName(),
                            caregiver.getPhone(),
                            rating.getStars(), rating.getComment(), rating.getReviewedAt(),
                            request.getCheckedInAt(), request.getCheckInCategory(), request.getLateCheckInReason(),
                            request.getCheckedOutAt(), request.getCheckOutCategory(), rating.getHandledAt());
                }));
    }

    @Override
    @Transactional
    public void handleReview(CustomUserDetails actor, String bookingId) {
        requireManager(actor);
        var request = requests.findManagedReviewedBookingForUpdate(bookingId, actor.id())
                .orElseThrow(ResourceNotFoundException::new);
        var rating = ratings.extractReview(request).orElseThrow(ResourceNotFoundException::new);
        if (rating.getStars() < 1 || rating.getStars() > 2) {
            throw new ConflictException("Chỉ xử lý đánh giá 1 hoặc 2 sao.");
        }
        if (rating.getHandledAt() == null) {
            rating.setHandledAt(now());
            ratings.save(rating);
        }
    }

    private void requireManager(CustomUserDetails actor) {
        if (actor == null || actor.role() != UserRole.MANAGER) {
            throw new ForbiddenException();
        }
    }

    private HistoryItem historyItem(ServiceRequest request, UserRole role, CaregiverJobReview rating, LocalDateTime time) {
        var caregiver = request.getCaregiver();
        boolean customer = isCustomer(role);
        return new HistoryItem(request.getId(), request.getServiceName(), request.careStatusAt(time), request.getRequestedTime(),
                request.getScheduledEnd(), request.getCheckedInAt(), request.getCheckedOutAt(),
                request.getCareReport(), customer ? request.familyCareProgress() : null,
                rating == null ? null : review(rating),
                customer && caregiver != null ? caregiver.getId() : null,
                customer && caregiver != null ? caregiver.getFullName() : null);
    }

    private Review review(CaregiverJobReview rating) {
        return new Review(rating.getStars(), rating.getComment(), rating.getReviewedAt(), "Khách hàng ẩn danh");
    }

    private Review starsOnly(CaregiverJobReview rating) {
        return new Review(rating.getStars(), null, null, null);
    }

    private boolean isCustomer(UserRole role) {
        return role == UserRole.FAMILY_MEMBER || role == UserRole.ELDER;
    }

    private UserRole requireParticipant(CustomUserDetails actor) {
        if (actor == null
                || (actor.role() != UserRole.CAREGIVER && !isCustomer(actor.role()))) {
            throw new ForbiddenException();
        }
        return actor.role();
    }

    private LocalDateTime now() {
        return LocalDateTime.now(CaregiverSchedule.WORK_ZONE).truncatedTo(ChronoUnit.MICROS);
    }
}
