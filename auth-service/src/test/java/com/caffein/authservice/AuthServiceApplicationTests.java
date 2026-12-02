package com.caffein.authservice;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@AutoConfigureMockMvc
@SpringBootTest
class AuthServiceApplicationTests {

    @Test
    void contextLoads() {
    }

    @Autowired MockMvc mvc;

    @Test
    void servesDomainQueries() throws Exception {
        var principal = com.caffein.authservice.model.User.builder().email("test@example.org").build();
        mvc.perform(get("/api/v1/users/me").with(user(principal)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value("test@example.org"))
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(get("/api/v1/users/me/authorities").with(user(principal)))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
    }
}
