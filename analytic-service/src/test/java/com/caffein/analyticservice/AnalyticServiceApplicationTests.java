package com.caffein.analyticservice;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@AutoConfigureMockMvc
@SpringBootTest
class AnalyticServiceApplicationTests {

    @Test
    void contextLoads() {
    }

    @Autowired MockMvc mvc;

    @Test
    void servesDomainQueries() throws Exception {
        var id = UUID.randomUUID();
        mvc.perform(get("/api/v1/analytics/courses/{id}/enrollments", id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/analytics/courses/{id}/attendance", id)
                .param("startDate", "2026-01-01").param("endDate", "2026-01-02"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/v1/analytics/courses/{id}/attendance", id)
                .param("startDate", "2026-01-02").param("endDate", "2026-01-01"))
                .andExpect(status().isBadRequest());
    }
}
