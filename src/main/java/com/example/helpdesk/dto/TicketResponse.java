package com.example.helpdesk.dto;

import com.example.helpdesk.entity.Priority;
import com.example.helpdesk.entity.Status;
import com.example.helpdesk.entity.Ticket;
import java.time.Instant;

public record TicketResponse(Long id, String title, String description, Priority priority,
                             Status status, Instant createdAt, Instant updatedAt) {
    public static TicketResponse from(Ticket ticket) {
        return new TicketResponse(ticket.getId(), ticket.getTitle(), ticket.getDescription(),
                ticket.getPriority(), ticket.getStatus(), ticket.getCreatedAt(), ticket.getUpdatedAt());
    }
}
