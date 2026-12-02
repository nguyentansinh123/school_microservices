package com.caffein.authservice.kafka.producer;

import com.caffein.authservice.kafka.producer.kafkaDTO.UserKafkaDTOMapper;
import com.caffein.authservice.model.User;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class UserProducer {
    private final KafkaTemplate<String, JsonNode> kafka;
    private final UserKafkaDTOMapper mapper;
    private final ObjectMapper json;
    private final EntityManager entities;

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueueRegistration(User user) {
        JsonNode payload = json.valueToTree(mapper.toKafkaDTO(user));
        entities.persist(new PendingRegistration(user.getId(), payload.toString()));
    }

    @Scheduled(fixedDelayString = "${outbox.delay-ms:1000}")
    @Transactional(rollbackFor = Exception.class)
    public void publishBatch() throws JsonProcessingException {
        var batch = entities.createQuery("from PendingRegistration order by userId", PendingRegistration.class)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).setMaxResults(25).getResultList();
        for (var event : batch) {
            kafka.send("pushUserFromAuthServiceToStudentServiceTopic", event.getUserId(),
                    json.readTree(event.getPayload())).join();
            entities.remove(event);
        }
    }
}
