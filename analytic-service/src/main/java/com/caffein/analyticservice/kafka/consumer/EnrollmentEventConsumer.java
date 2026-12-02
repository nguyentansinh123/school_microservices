package com.caffein.analyticservice.kafka.consumer;

import com.caffein.analyticservice.kafka.EnrollmentEvent;
import com.caffein.analyticservice.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EnrollmentEventConsumer {

    private final AnalyticsService analyticsService;

    @KafkaListener(topics = "enrollment-events", groupId = "analytics-group",
            properties = "spring.json.value.default.type=com.caffein.analyticservice.kafka.EnrollmentEvent")
    public void handleEnrollmentEvent(EnrollmentEvent event) {
        analyticsService.processEnrollmentEvent(event);
    }
}
