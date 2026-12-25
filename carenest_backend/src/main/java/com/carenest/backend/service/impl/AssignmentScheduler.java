package com.carenest.backend.service.impl;

import com.carenest.backend.service.AutomaticAssignmentService;
import com.carenest.backend.service.CareBookingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@RequiredArgsConstructor
@Slf4j
public class AssignmentScheduler {
    private final AutomaticAssignmentService assignment;

    @Scheduled(fixedDelayString = "${carenest.assignment.poll-ms:15000}")
    public void tick() {
        for (String id : assignment.due()) {
            process(id);
        }
    }

    @TransactionalEventListener
    public void bookingPaid(CareBookingService.Paid event) {
        process(event.bookingId());
    }

    @TransactionalEventListener
    public void bookingReadyForMatching(CareBookingService.ReadyForMatching event) {
        process(event.bookingId());
    }

    private void process(String id) {
        try {
            assignment.process(id);
        } catch (RuntimeException error) {
            log.error("Assignment processing failed for booking {}", id, error);
            try {
                assignment.recordFailure(id);
            } catch (RuntimeException trackingError) {
                log.error("Could not record assignment failure for booking {}", id, trackingError);
            }
        }
    }
}
