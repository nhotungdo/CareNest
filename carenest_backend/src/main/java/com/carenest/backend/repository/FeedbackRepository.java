package com.carenest.backend.repository;

import com.carenest.backend.entity.Feedback;
import com.carenest.backend.enums.FeedbackCategory;
import com.carenest.backend.enums.FeedbackStatus;
import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedbackRepository extends JpaRepository<Feedback, String> {
    Page<Feedback> findByCategoryAndStatus(FeedbackCategory category, FeedbackStatus status, Pageable page);
    Page<Feedback> findByCategoryInOrderByCreatedAtDesc(Collection<FeedbackCategory> categories, Pageable page);
}
