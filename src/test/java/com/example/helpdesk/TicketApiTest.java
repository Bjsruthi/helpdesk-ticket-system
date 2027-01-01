package com.example.helpdesk;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:helpdesk;MODE=MySQL",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class TicketApiTest {
    private static final String API = "/api/tickets";
    private static final String JSON = "application/json";
    private static final String BODY = """
            {"title":"VPN","description":"Connection fails","priority":"HIGH"}
            """;

    @Autowired
    MockMvc mvc;

    @Test
    void ticketLifecycle() throws Exception {
        String url = mvc.perform(post(API).contentType(JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.updatedAt").exists())
                .andReturn().getResponse().getHeader("Location");

        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("VPN"));
        mvc.perform(patch(url + "/status").contentType(JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        mvc.perform(put(url).contentType(JSON).content(BODY.replace("HIGH", "LOW")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.priority").value("LOW"))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        for (String query : new String[]{"", "?priority=LOW", "?status=IN_PROGRESS",
                "?status=IN_PROGRESS&priority=LOW"}) {
            mvc.perform(get(API + query)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        }
        mvc.perform(get(API + "?status=OPEN&priority=LOW")).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get(API + "?status=IN_PROGRESS&priority=HIGH")).andExpect(jsonPath("$").isEmpty());
        mvc.perform(delete(url)).andExpect(status().isNoContent());
        mvc.perform(get(url)).andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void rejectsInvalidInputs() throws Exception {
        mvc.perform(post(API).contentType(JSON).content("{}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists());
        mvc.perform(patch(API + "/1/status").contentType(JSON).content("{\"status\":\"INVALID\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(API + "?priority=INVALID")).andExpect(status().isBadRequest());
    }

    @Test
    void exposesHealthAndDocumentation() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/tickets'].post").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
