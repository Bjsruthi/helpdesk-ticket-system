package com.example.helpdesk.dto;

import com.example.helpdesk.entity.Priority;
import com.example.helpdesk.entity.Status;
import jakarta.validation.constraints.*;

public record TicketRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 4000) String description,
        @NotNull Priority priority,
        Status status
) {}
