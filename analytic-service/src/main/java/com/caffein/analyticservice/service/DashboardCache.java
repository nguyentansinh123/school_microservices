package com.caffein.analyticservice.service;

import com.caffein.analyticservice.dto.DashboardSummaryDTO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
@Slf4j
public class DashboardCache {
    private final AnalyticsService analytics;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    @Value("${analytics.dashboard-cache.enabled:false}")
    private boolean enabled;

    public DashboardSummaryDTO summary() {
        if (!enabled) return analytics.getDashboardSummary();
        String key = "school:analytics:dashboard:v1:" + LocalDate.now();
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) return json.readValue(cached, DashboardSummaryDTO.class);
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("Dashboard cache read failed", ex);
            return analytics.getDashboardSummary();
        }
        var result = analytics.getDashboardSummary();
        try {
            redis.opsForValue().set(key, json.writeValueAsString(result), Duration.ofSeconds(30));
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("Dashboard cache write failed", ex);
        }
        return result;
    }
}
