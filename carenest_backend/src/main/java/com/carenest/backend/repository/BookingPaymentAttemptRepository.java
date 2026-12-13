package com.carenest.backend.repository;

import com.carenest.backend.entity.BookingPaymentAttempt;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingPaymentAttemptRepository extends JpaRepository<BookingPaymentAttempt, String> {
    Optional<BookingPaymentAttempt> findFirstByRequest_IdOrderByCreatedAtDescIdDesc(String requestId);
    Optional<BookingPaymentAttempt> findByIdAndRequest_Id(String id, String requestId);
}
