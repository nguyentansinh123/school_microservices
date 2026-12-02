package com.caffein.schoolcourseservice;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@AutoConfigureMockMvc
@SpringBootTest
class SchoolCourseServiceApplicationTests {

    @Test
    void contextLoads() {
    }

    @Autowired MockMvc mvc;

    @Test
    void servesDomainQueries() throws Exception {
        mvc.perform(get("/api/v1/cs/schedules").param("day", "MONDAY"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
        mvc.perform(get("/api/v1/cs/schedules").param("day", "INVALID")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/cs/schedules/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/cs/courses/{id}/schedules", UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void updatesAnExistingSubject() throws Exception {
        var response = mvc.perform(post("/api/v1/cs/subjects").contentType("application/json")
                        .content("""
                                {"name":"Route test subject","department":"Science"}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse();
        String id = com.jayway.jsonpath.JsonPath.read(response.getContentAsString(), "$.id");
        mvc.perform(put("/api/v1/cs/subjects/{id}", id).contentType("application/json")
                        .content("""
                                {"name":"Route test subject","department":"Physics"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.department").value("Physics"));
        mvc.perform(get("/api/v1/cs/subjects/{id}", id)).andExpect(jsonPath("$.department").value("Physics"));
    }
}
