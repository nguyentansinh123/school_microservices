package com.caffein.analyticservice.kafka.consumer;

import com.caffein.analyticservice.kafka.AttendanceRecordedEvent;
import com.caffein.analyticservice.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AttendanceEventConsumer {

    private final AnalyticsService analyticsService;

    @KafkaListener(topics = "attendance-events", groupId = "analytics-group",
            properties = "spring.json.value.default.type=com.caffein.analyticservice.kafka.AttendanceRecordedEvent")
    public void handleAttendanceEvent(AttendanceRecordedEvent event) {
        analyticsService.processAttendanceEvent(event);
    }
}
