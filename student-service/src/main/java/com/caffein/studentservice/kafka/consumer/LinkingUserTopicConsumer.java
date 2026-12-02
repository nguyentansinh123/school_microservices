package com.caffein.studentservice.kafka.consumer;

import org.springframework.util.backoff.FixedBackOff;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.context.annotation.Bean;
import com.caffein.studentservice.dto.UserDTO;
import com.caffein.studentservice.service.studentService.IStudentService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LinkingUserTopicConsumer {
    private final IStudentService studentService;

    @Bean
    DefaultErrorHandler userProjectionRetry() {
        return new DefaultErrorHandler(
                new FixedBackOff(2000, FixedBackOff.UNLIMITED_ATTEMPTS));
    }

    @KafkaListener(topics = "pushUserFromAuthServiceToStudentServiceTopic", groupId = "mysuperGroup")
    public void consume(UserDTO message) {
        if (message.getRoles() != null && message.getRoles().stream()
                .anyMatch(role -> "ROLE_STUDENT".equals(role.getName()))) {
            studentService.createStudentFromUser(message);
        }
    }
}
