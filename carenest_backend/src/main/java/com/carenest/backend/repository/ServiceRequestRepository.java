package com.carenest.backend.repository;

import com.carenest.backend.entity.ServiceRequest;
import com.carenest.backend.enums.ServiceRequestStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ServiceRequestRepository extends JpaRepository<ServiceRequest, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ServiceRequest r where r.id = :id")
    Optional<ServiceRequest> findForAssignment(@Param("id") String id);

    @Query("""
            select count(r) > 0 from ServiceRequest r
            where r.caregiver.id = :id and r.status = :status
            and r.requestedTime < :end and (r.scheduledEnd is null or r.scheduledEnd > :start)
            """)
    boolean hasAssignmentConflict(@Param("id") String id, @Param("status") ServiceRequestStatus status,
            @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    List<ServiceRequest> findByCaregiver_IdAndStatusAndScheduledEndGreaterThan(
            String id, ServiceRequestStatus status, LocalDateTime time);

    @Query("""
            select r from ServiceRequest r
            where r.familyMember.id = :familyId
              and exists (
                select g from ElderGuardian g
                where g.elder = r.elder and g.familyMember.id = :familyId
              )
              and r.checkedInAt is not null
            order by coalesce(r.checkedOutAt, r.checkedInAt) desc, r.id
            """)
    List<ServiceRequest> recentCareActivity(@Param("familyId") String familyId, Pageable limit);

    boolean existsByCaregiver_IdAndStatus(String caregiverId, ServiceRequestStatus status);

    Optional<ServiceRequest> findByIdAndCaregiver_Id(String id, String caregiverId);

    @Query("""
            select r from ServiceRequest r left join r.caregiver c left join r.familyMember f
            where r.manager.id = :id and r.elder.managedByManager.id = :id
            and (:search = '' or locate(lower(:search), lower(r.serviceName)) > 0
                or locate(lower(:search), lower(r.elder.fullName)) > 0
                or locate(lower(:search), lower(c.fullName)) > 0
                or locate(lower(:search), lower(f.fullName)) > 0
                or locate(lower(:search), lower(cast(r.status as String))) > 0)
            """)
    Page<ServiceRequest> findCoordinationJobs(@Param("id") String id, @Param("search") String search, Pageable page);

    @Query("""
            select r.id from ServiceRequest r
            where r.status = :status and r.matchingState = :matchingState and r.caregiver is null
              and r.manager.id = r.elder.managedByManager.id
              and (r.paidAt is not null or r.paymentMethod = com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER)
              and r.catalogService is not null and r.bookedPriceVnd >= 0
              and r.scheduledEnd > r.requestedTime and r.requestedTime > :now
            order by r.requestedTime, r.id
            """)
    List<String> readyForMatching(ServiceRequestStatus status, ServiceRequest.MatchingState matchingState,
            LocalDateTime now, Pageable page);

    @Query("""
            select r.id from ServiceRequest r
            where r.status = :status and r.matchingState in :states and r.caregiver is null
              and (r.paidAt is not null or r.paymentMethod = com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER)
              and r.catalogService is not null and r.bookedPriceVnd >= 0
              and r.scheduledEnd > r.requestedTime
              and (r.matchingNextAt is null or r.matchingNextAt <= :now
                   or r.requestedTime <= :cutoff
                   or (r.matchingWarnedAt is null and r.matchingWarningDueAt <= :now))
            order by r.requestedTime, r.id
            """)
    List<String> dueForMatching(ServiceRequestStatus status, Collection<ServiceRequest.MatchingState> states,
            LocalDateTime now, LocalDateTime cutoff, Pageable page);

    @Query("""
            select r from ServiceRequest r
            where r.familyMember.id = :familyId
              and (r.matchingWarnedAt is not null or r.matchingFailedAt is not null)
              and exists (select g from ElderGuardian g where g.elder = r.elder and g.familyMember.id = :familyId)
            order by coalesce(r.matchingFailedAt, r.matchingWarnedAt) desc, r.id
            """)
    List<ServiceRequest> findMatchingNotices(String familyId, Pageable page);

    @Query("""
            select r from ServiceRequest r
            where r.elder.id = :elderId
              and (r.matchingWarnedAt is not null or r.matchingFailedAt is not null)
            order by coalesce(r.matchingFailedAt, r.matchingWarnedAt) desc, r.id
            """)
    List<ServiceRequest> findMatchingNoticesByElder(@Param("elderId") String elderId, Pageable page);

    Optional<ServiceRequest> findByIdAndElder_Id(String id, String elderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ServiceRequest r where r.id = :id and r.elder.id = :elderId")
    Optional<ServiceRequest> findElderDraftForUpdate(@Param("id") String id, @Param("elderId") String elderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ServiceRequest r where r.id = :id and r.familyMember.id = :familyId")
    Optional<ServiceRequest> findFamilyDraftForUpdate(String id, String familyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ServiceRequest r where r.id = :id and r.elder.id = :elderId")
    Optional<ServiceRequest> findElderRequestForUpdate(@Param("id") String id, @Param("elderId") String elderId);

    Optional<ServiceRequest> findByIdAndElder_Id(String id, String elderId);

    @Query("""
            select r from ServiceRequest r
            where r.elder.id = :elderId
              and (r.matchingWarnedAt is not null or r.matchingFailedAt is not null)
            order by coalesce(r.matchingFailedAt, r.matchingWarnedAt) desc, r.id
            """)
    List<ServiceRequest> findMatchingNoticesForElder(@Param("elderId") String elderId, Pageable page);

    @Query("""
            select r from ServiceRequest r
            where r.id = :id and r.familyMember.id = :familyId
              and exists (
                select g from ElderGuardian g
                where g.elder = r.elder and g.familyMember.id = :currentFamilyId
              )
            """)
    Optional<ServiceRequest> findByIdAndFamilyMember_IdAndElder_FamilyMember_Id(
            @Param("id") String id,
            @Param("familyId") String familyId,
            @Param("currentFamilyId") String currentFamilyId);

    List<ServiceRequest> findTop10ByElder_IdAndStatusAndFamilyRejectionReasonIsNotNullAndWatchRejectionSeenAtIsNullOrderByFamilyDecidedAtAsc(
            String elderId, ServiceRequestStatus status);

    @Query("""
            select r from ServiceRequest r
            where r.elder.id = :elderId
              and r.watchRejectionSeenAt is null
              and (r.matchingState = com.carenest.backend.entity.ServiceRequest.MatchingState.MATCHING_FAILED
                   or (r.status = com.carenest.backend.enums.ServiceRequestStatus.NOT_PERFORMED
                       and r.matchingReason = 'PAYMENT_TIMEOUT_FOR_MATCHING'))
            order by coalesce(r.matchingFailedAt, r.requestedTime) asc, r.id asc
            """)
    List<ServiceRequest> findWatchStaffBusyNotices(@Param("elderId") String elderId, Pageable page);

    @Query("""
            select r from ServiceRequest r
            where r.elder.id = :elderId
              and r.watchRejectionSeenAt is null
              and (r.status = com.carenest.backend.enums.ServiceRequestStatus.ASSIGNED
                   or (r.status = com.carenest.backend.enums.ServiceRequestStatus.FAMILY_APPROVED
                       and (r.paidAt is not null or r.paymentMethod = com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER)
                       and r.matchingState <> com.carenest.backend.entity.ServiceRequest.MatchingState.MATCHING_FAILED))
            order by coalesce(r.assignedAt, r.paidAt, r.bookingConfirmedAt, r.requestedTime) asc, r.id asc
            """)
    List<ServiceRequest> findWatchBookingProgressNotices(@Param("elderId") String elderId, Pageable page);

    String DRAFT_END = """
            coalesce(r.scheduledEnd, timestampadd(minute,
                (select c.durationMinutes from CatalogService c where c = r.catalogService),
                r.requestedTime))
            """;

    String GUARDIAN_FILTER = """
            from ServiceRequest r
            where r.familyMember.id = :familyId
              and exists (
                select g from ElderGuardian g
                where g.elder = r.elder and g.familyMember.id = :familyId
              )
              and (r.status <> DRAFT_WAITING_FAMILY or
                   (r.scheduledEnd is null and r.catalogService is null) or
            """ + DRAFT_END + " > :now)";

    String GUARDIAN_REQUESTS = "select r " + GUARDIAN_FILTER;

    @Query(GUARDIAN_REQUESTS)
    Page<ServiceRequest> findByGuardianRequestAndElder(String familyId, LocalDateTime now, Pageable page);

    @Query(value = GUARDIAN_REQUESTS + " " + """
            order by case
                       when r.status = DRAFT_WAITING_FAMILY then 0
                       when r.status = FAMILY_APPROVED and r.paidAt is null then 1
                       when r.status = IN_PROGRESS then 2
                       when r.status = FAMILY_APPROVED and r.matchingState <> MATCHING_FAILED then 3
                       when r.status = ASSIGNED then 4
                       when r.status = COMPLETED then 5
                       when r.status = NOT_PERFORMED then 6
                       else 7
                     end,
                     case when r.status in (DRAFT_WAITING_FAMILY, ASSIGNED)
                            or (r.status = FAMILY_APPROVED and
                                (r.paidAt is null or r.matchingState <> MATCHING_FAILED))
                          then r.requestedTime else null end asc,
                     r.requestedTime desc, r.id asc
            """, countQuery = "select count(r) " + GUARDIAN_FILTER)
    Page<ServiceRequest> findForGuardianReview(String familyId, LocalDateTime now, Pageable page);

    String ELDER_REQUESTS = """
            select r from ServiceRequest r
            where r.elder.id = :elderId
              and (r.status <> DRAFT_WAITING_FAMILY or
                   (r.scheduledEnd is null and r.catalogService is null) or
            """ + DRAFT_END + " > :now)";

    @Query(ELDER_REQUESTS)
    Page<ServiceRequest> findByElderRequest(@Param("elderId") String elderId, @Param("now") LocalDateTime now, Pageable page);

    @Query(ELDER_REQUESTS + " " + """
            order by case when r.status = DRAFT_WAITING_FAMILY then 0 else 1 end,
                     r.requestedTime asc
            """)
    Page<ServiceRequest> findForElderReview(@Param("elderId") String elderId, @Param("now") LocalDateTime now, Pageable page);

    @Query("""
            select r from ServiceRequest r
            where r.elder.id = :elderId
              and (r.status in :terminal
                   or (r.status = ASSIGNED
                       and r.checkedInAt is null and r.scheduledEnd <= :now)
                   or (r.status = FAMILY_APPROVED
                       and (r.paidAt is not null or r.paymentMethod = com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER)
                       and r.caregiver is null and r.requestedTime <= :now))
            order by r.requestedTime desc, r.id desc
            """)
    Page<ServiceRequest> findElderJobHistory(@Param("elderId") String elderId,
            @Param("terminal") Collection<ServiceRequestStatus> terminal,
            @Param("now") LocalDateTime now, Pageable page);

    String ELDER_REQUESTS = """
            select r from ServiceRequest r
            where r.elder.id = :elderId
              and (r.status <> DRAFT_WAITING_FAMILY or
                   (r.scheduledEnd is null and r.catalogService is null) or
            """ + DRAFT_END + " > :now)";

    @Query(ELDER_REQUESTS)
    Page<ServiceRequest> findByElderNonExpired(@Param("elderId") String elderId, @Param("now") LocalDateTime now, Pageable page);

    @Query(ELDER_REQUESTS + " " + """
            order by case when r.status = DRAFT_WAITING_FAMILY then 0 else 1 end,
                     r.requestedTime asc
            """)
    Page<ServiceRequest> findForElderReview(@Param("elderId") String elderId, @Param("now") LocalDateTime now, Pageable page);

    @Query("""
            select r from ServiceRequest r
            where r.status = DRAFT_WAITING_FAMILY
              and (r.scheduledEnd is not null or r.catalogService is not null)
              and
            """ + DRAFT_END + " <= :now")
    List<ServiceRequest> findExpiredDrafts(@Param("now") LocalDateTime now, Pageable page);

    @Query("""
            select r from ServiceRequest r
            where r.status = FAMILY_APPROVED
              and r.paidAt is null
              and r.paymentMethod = com.carenest.backend.enums.BookingPaymentMethod.PAY_NOW
              and r.requestedTime <= :matchingCutoff
            """)
    List<ServiceRequest> findOverdueUnpaidApproved(@Param("matchingCutoff") LocalDateTime matchingCutoff, Pageable page);

    @Modifying
    @Query("delete from ServiceRequest r where r.status = DRAFT_WAITING_FAMILY and "
            + DRAFT_END + " <= :now")
    int deleteExpiredDrafts(LocalDateTime now);

    @Query("""
            select r from ServiceRequest r
            where ((:family = true and r.familyMember.id = :actor
                    and exists (
                      select g from ElderGuardian g
                      where g.elder = r.elder and g.familyMember.id = :actor
                    ))
                or (:family = false and r.caregiver.id = :actor
                    and (r.matchingState = CONFIRMED or r.assignedAt is not null or r.status = COMPLETED)))
              and (r.status in :terminal
                   or (r.status = ASSIGNED
                       and r.checkedInAt is null and r.scheduledEnd <= :now)
                   or (:family = true and r.status = FAMILY_APPROVED
                       and (r.paidAt is not null or r.paymentMethod = com.carenest.backend.enums.BookingPaymentMethod.PAY_LATER)
                       and r.caregiver is null and r.requestedTime <= :now))
            order by r.requestedTime desc, r.id desc
            """)
    Page<ServiceRequest> jobHistory(@Param("actor") String actor, @Param("family") boolean family,
            @Param("terminal") Collection<ServiceRequestStatus> terminal,
            @Param("now") LocalDateTime now, Pageable page);

    @Query("""
            select r from ServiceRequest r
            where r.elder.id = :elderId
              and (r.status in :terminal
                   or (r.status = ASSIGNED
                       and r.checkedInAt is null and r.scheduledEnd <= :now)
                   or (r.status = FAMILY_APPROVED
                       and r.paidAt is not null and r.caregiver is null and r.requestedTime <= :now))
            order by r.requestedTime desc, r.id desc
            """)
    Page<ServiceRequest> findElderJobHistory(@Param("elderId") String elderId,
            @Param("terminal") Collection<ServiceRequestStatus> terminal,
            @Param("now") LocalDateTime now, Pageable page);
    Page<ServiceRequest> findByElder_Id(String elderId, Pageable page);
    Page<ServiceRequest> findByManager_IdAndElder_ManagedByManager_Id(String id, String managerId, Pageable page);

    @Query("""
            select r from ServiceRequest r
            where r.manager.id = :managerId and r.elder.managedByManager.id = :managerId
              and r.caregiver is not null and r.reviewJson is not null
              and (:needsReview = false
                   or (cast(function('json_extract', r.reviewJson, '$.stars') as double) in (1, 2)
                       and function('json_extract', r.reviewJson, '$.handledAt') is null))
            order by r.checkedOutAt desc, r.id desc
            """)
    Page<ServiceRequest> findManagedReviewedBookings(@Param("managerId") String managerId,
            @Param("needsReview") boolean needsReview, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select r from ServiceRequest r
            where r.id = :id and r.manager.id = :managerId and r.elder.managedByManager.id = :managerId
              and r.caregiver is not null and r.reviewJson is not null
            """)
    Optional<ServiceRequest> findManagedReviewedBookingForUpdate(@Param("id") String id,
            @Param("managerId") String managerId);
    Page<ServiceRequest> findByCaregiver_IdAndStatusIn(String id, Collection<ServiceRequestStatus> statuses, Pageable page);
    Optional<ServiceRequest> findFirstByElder_IdAndStatusOrderByCreatedAtDesc(String elderId, ServiceRequestStatus status);
    List<ServiceRequest> findByManager_Id(String managerId);
}
