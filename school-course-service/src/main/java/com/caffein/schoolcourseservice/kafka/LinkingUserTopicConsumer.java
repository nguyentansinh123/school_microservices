package com.caffein.schoolcourseservice.kafka;

import org.springframework.util.backoff.FixedBackOff;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.context.annotation.Bean;
import com.caffein.schoolcourseservice.dto.user.UserDTO;
import com.caffein.schoolcourseservice.service.teacherService.ITeacherService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class LinkingUserTopicConsumer {

    private final ITeacherService teacherService;

    @Bean
    DefaultErrorHandler userProjectionRetry() {
        return new DefaultErrorHandler(
                new FixedBackOff(2000, FixedBackOff.UNLIMITED_ATTEMPTS));
    }

    @KafkaListener(topics = "pushUserFromAuthServiceToStudentServiceTopic", groupId = "mysuperGroupnumbertwo")
    public void consume(UserDTO message) {
        if (message.getRoles() != null && message.getRoles().stream()
                .anyMatch(role -> "ROLE_TEACHER".equals(role.getName()))) {
            teacherService.createTeacherFromUser(message);
        }
    }
}
