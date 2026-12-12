package com.carenest.backend.service.impl;

import com.carenest.backend.service.AutomaticAssignmentService;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@RequiredArgsConstructor
@Slf4j
public class AssignmentScheduler {
    private final AutomaticAssignmentService assignment;

    @Value("${carenest.assignment.auto-start:false}")
    private boolean autoStart;

    @Scheduled(fixedDelayString = "${carenest.assignment.poll-ms:15000}")
    public void tick() {
        for (String id : assignment.due()) {
            process(id, assignment::expire);
        }
        if (autoStart) {
            for (String id : assignment.readyIds()) {
                process(id, assignment::startAutomatically);
            }
        }
    }

    private void process(String id, Consumer<String> action) {
        try {
            action.accept(id);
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
