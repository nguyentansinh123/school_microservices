package com.caffein.authservice.kafka.producer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor
@AllArgsConstructor
class PendingRegistration {
    @Id private String userId;
    @Column(nullable = false, columnDefinition = "text")
    private String payload;
}
