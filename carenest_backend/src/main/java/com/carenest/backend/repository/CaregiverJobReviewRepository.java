package com.carenest.backend.repository;

import com.carenest.backend.entity.CaregiverJobReview;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CaregiverJobReviewRepository extends JpaRepository<CaregiverJobReview, String> {
    interface Totals {
        Long getTotal();
        Double getAverage();
    }

    @Query("""
            select count(r) as total, avg(r.stars) as average from CaregiverJobReview r
            where r.booking.caregiver.id = :caregiverId
            """)
    Totals totals(String caregiverId);

    @Query("""
            select r from CaregiverJobReview r where r.booking.caregiver.id = :caregiverId
            order by r.reviewedAt desc, r.bookingId desc
            """)
    Page<CaregiverJobReview> reviews(String caregiverId, Pageable page);
}
