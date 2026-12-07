package com.carenest.backend.service.impl;

import com.carenest.backend.dto.request.CreateBookingRequest;
import com.carenest.backend.dto.response.BookingResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.entity.Booking;
import com.carenest.backend.enums.FamilyLinkStatus;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.exception.NotImplementedException;
import com.carenest.backend.repository.BookingRepository;
import com.carenest.backend.security.CustomUserDetails;
import com.carenest.backend.service.BookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookingServiceImpl implements BookingService {
    private final BookingRepository repository;

    @Override
    public PageResponse<BookingResponse> list(CustomUserDetails actor, int page, int size) {
        var pageable = ApiPage.of(page, size);
        Page<Booking> bookings = switch (actor.role()) {
            case elderly -> repository.findByElderlyUser_Id(actor.id(), pageable);
            case caregiver -> repository.findByCaregiverUser_Id(actor.id(), pageable);
            case relative -> repository.findRelativeBookings(actor.id(), FamilyLinkStatus.active, pageable);
            case admin -> throw new ForbiddenException();
        };
        return PageResponse.from(bookings.map(this::toResponse));
    }

    @Override
    public BookingResponse create(CustomUserDetails actor, CreateBookingRequest request) {
        throw new NotImplementedException();
    }

    @Override
    public BookingResponse cancel(CustomUserDetails actor, Long id) {
        throw new NotImplementedException();
    }

    private BookingResponse toResponse(Booking entity) {
        return new BookingResponse(
                entity.getId(),
                entity.getElderlyUser().getId(),
                entity.getBookedByUser().getId(),
                entity.getCaregiverUser() == null ? null : entity.getCaregiverUser().getId(),
                entity.getService().getId(),
                entity.getScheduledAt(),
                entity.getDurationMinutes(),
                entity.getTotalPrice(),
                entity.getStatus(),
                entity.getNotes(),
                entity.getAddress(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
