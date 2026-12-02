package com.caffein.studentservice;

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
class StudentServiceApplicationTests {

    @Test
    void contextLoads() {
    }

    @Autowired MockMvc mvc;

    @Test
    void servesDomainQueries() throws Exception {
        mvc.perform(get("/api/v1/ss/enrollments/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/ss/enrollments/courses/{id}", UUID.randomUUID()).param("size", "5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.size").value(5));
    }
}
