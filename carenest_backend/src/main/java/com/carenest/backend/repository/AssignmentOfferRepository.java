package com.carenest.backend.repository;

import com.carenest.backend.entity.AssignmentOffer;
import com.carenest.backend.entity.AssignmentOffer.State;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AssignmentOfferRepository extends JpaRepository<AssignmentOffer, String> {
    List<AssignmentOffer> findByRequest_IdOrderByOfferedAtAscIdAsc(String requestId);
    Optional<AssignmentOffer> findByIdAndCaregiver_Id(String id, String caregiverId);

    @Query("select o.request.id from AssignmentOffer o where o.id = :id and o.caregiver.id = :caregiverId")
    Optional<String> ownedBookingId(String id, String caregiverId);
    List<AssignmentOffer> findAllByRequest_IdAndState(String requestId, State state);
    List<AssignmentOffer> findByCaregiver_IdAndStateAndExpiresAtAfterOrderByExpiresAt(
            String caregiverId, State state, LocalDateTime now);

}
