package com.caffein.studentservice.kafka;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EventOutbox {
    private final EntityManager entities;
    private final ObjectMapper json;
    private final KafkaTemplate<String, Object> kafka;

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(String topic, Map<String, Object> fields) {
        ObjectNode payload = json.valueToTree(fields);
        payload.put("eventId", UUID.randomUUID().toString());
        entities.persist(new PendingEvent(topic, fields.get("courseId").toString(), payload.toString()));
    }

    @Scheduled(fixedDelayString = "${outbox.delay-ms:1000}")
    @Transactional(rollbackFor = Exception.class)
    public void publishBatch() throws JsonProcessingException {
        var batch = entities.createQuery("from PendingEvent order by id", PendingEvent.class)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).setMaxResults(25).getResultList();
        for (var event : batch) {
            kafka.send(event.getTopic(), event.getCourseKey(), json.readTree(event.getPayload())).join();
            entities.remove(event);
        }
    }
}
