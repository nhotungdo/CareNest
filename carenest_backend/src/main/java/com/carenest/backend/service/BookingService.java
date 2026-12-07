package com.carenest.backend.service;

import com.carenest.backend.dto.request.CreateBookingRequest;
import com.carenest.backend.dto.response.BookingResponse;
import com.carenest.backend.dto.response.PageResponse;
import com.carenest.backend.security.CustomUserDetails;

public interface BookingService {
    PageResponse<BookingResponse> list(CustomUserDetails actor, int page, int size);

    BookingResponse create(CustomUserDetails actor, CreateBookingRequest request);

    BookingResponse cancel(CustomUserDetails actor, Long id);
}
