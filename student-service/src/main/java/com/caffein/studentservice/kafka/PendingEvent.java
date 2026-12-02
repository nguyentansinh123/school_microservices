package com.caffein.studentservice.kafka;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
public class PendingEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String topic;
    private String courseKey;
    @Column(nullable = false, columnDefinition = "text")
    private String payload;

    PendingEvent(String topic, String courseKey, String payload) {
        this.topic = topic;
        this.courseKey = courseKey;
        this.payload = payload;
    }
}
