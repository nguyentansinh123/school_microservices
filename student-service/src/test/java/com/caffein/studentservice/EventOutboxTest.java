package com.caffein.studentservice;

import com.caffein.studentservice.kafka.EventOutbox;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {"outbox.delay-ms=3600000", "spring.kafka.listener.auto-startup=false"})
class EventOutboxTest {
    @Autowired EventOutbox outbox;
    @Autowired JdbcTemplate sql;
    @Autowired TransactionTemplate transactions;
    @MockitoBean KafkaTemplate<String, Object> producer;

    @Test
    void rollbackAndBrokerFailurePreserveDatabaseConsistency() throws Exception {
        var payload = Map.<String, Object>of("courseId", "course-a");
        transactions.executeWithoutResult(tx -> {
            outbox.enqueue("attendance-events", payload);
            tx.setRollbackOnly();
        });
        assertThat(count()).isZero();

        transactions.executeWithoutResult(tx -> outbox.enqueue("attendance-events", payload));
        when(producer.send(eq("attendance-events"), eq("course-a"), any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker offline")))
                .thenReturn(CompletableFuture.completedFuture(null));
        assertThatThrownBy(outbox::publishBatch).hasRootCauseMessage("broker offline");
        assertThat(count()).isOne();
        outbox.publishBatch();
        assertThat(count()).isZero();
    }

    private long count() {
        return sql.queryForObject("select count(*) from pending_event", Long.class);
    }
}
