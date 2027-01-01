package com.example.helpdesk.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.example.helpdesk.entity.Status;
import com.example.helpdesk.exception.TicketNotFoundException;
import com.example.helpdesk.service.TicketService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TicketController.class)
class TicketControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean TicketService service;

    @Test
    void putReportsAllInvalidFieldsBeforeCallingService() throws Exception {
        mvc.perform(put("/api/tickets/7").contentType("application/json").content("""
                {"title":"   ","description":"","priority":null}
                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.description").exists())
                .andExpect(jsonPath("$.errors.priority").exists());
        verifyNoInteractions(service);
    }

    @Test
    void patchRequiresStatus() throws Exception {
        mvc.perform(patch("/api/tickets/7/status").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").exists());
        verifyNoInteractions(service);
    }

    @Test
    void missingStatusTargetReturnsProblemDetail() throws Exception {
        when(service.changeStatus(7, Status.RESOLVED)).thenThrow(new TicketNotFoundException(7));
        mvc.perform(patch("/api/tickets/7/status").contentType("application/json")
                        .content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.detail").value("Ticket 7 was not found."));
    }
}
