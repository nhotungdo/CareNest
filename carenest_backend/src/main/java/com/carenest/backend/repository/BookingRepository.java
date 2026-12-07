package com.carenest.backend.repository;

import com.carenest.backend.entity.Booking;
import com.carenest.backend.enums.BookingStatus;
import com.carenest.backend.enums.FamilyLinkStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    Page<Booking> findByElderlyUser_Id(Long userId, Pageable pageable);
    Page<Booking> findByCaregiverUser_Id(Long userId, Pageable pageable);
    Page<Booking> findByStatus(BookingStatus status, Pageable pageable);
    @Query("""
            select b from Booking b
            where b.bookedByUser.id = :relativeId and exists (
                select 1 from FamilyLink link
                where link.elderlyUser = b.elderlyUser
                    and link.elderlyUser.role = com.carenest.backend.enums.UserRole.elderly
                    and link.relativeUser.id = :relativeId
                    and link.status = :status
            )
            """)
    Page<Booking> findRelativeBookings(@Param("relativeId") Long relativeId,
            @Param("status") FamilyLinkStatus status, Pageable pageable);
}
