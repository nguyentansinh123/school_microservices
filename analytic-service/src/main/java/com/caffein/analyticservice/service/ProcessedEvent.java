package com.caffein.analyticservice.service;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.util.UUID;

@Entity
class ProcessedEvent {
    @Id private UUID id;

    protected ProcessedEvent() {}
    ProcessedEvent(UUID id) { this.id = id; }
}
