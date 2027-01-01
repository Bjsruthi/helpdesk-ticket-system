package com.example.helpdesk.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.helpdesk.dto.TicketRequest;
import com.example.helpdesk.dto.TicketResponse;
import com.example.helpdesk.entity.*;
import com.example.helpdesk.exception.TicketNotFoundException;
import com.example.helpdesk.repository.TicketRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {
    @Mock TicketRepository tickets;
    @InjectMocks TicketService service;

    private final Ticket ticket = new Ticket("VPN", "Timeout", Priority.HIGH);
    private final TicketRequest request = new TicketRequest("DNS", "Lookup failed", Priority.LOW, Status.RESOLVED);

    @Test
    void createHonorsExplicitStatus() {
        when(tickets.saveAndFlush(any(Ticket.class))).thenAnswer(call -> call.getArgument(0));
        TicketResponse result = service.create(request);
        assertThat(result.status()).isEqualTo(Status.RESOLVED);
        assertThat(result.title()).isEqualTo(request.title());
    }

    @Test
    void mapsFilteredTicketsInRepositoryOrder() {
        Ticket other = new Ticket("Mail", "Offline", Priority.HIGH);
        when(tickets.filter(Status.OPEN, Priority.HIGH)).thenReturn(List.of(ticket, other));
        assertThat(service.list(Status.OPEN, Priority.HIGH))
                .extracting(TicketResponse::title).containsExactly("VPN", "Mail");
    }

    @Test
    void updateReplacesDetailsAndExplicitStatus() {
        when(tickets.findById(7L)).thenReturn(Optional.of(ticket));
        TicketResponse result = service.update(7, request);
        assertThat(result.title()).isEqualTo(request.title());
        assertThat(result.description()).isEqualTo(request.description());
        assertThat(result.priority()).isEqualTo(Priority.LOW);
        assertThat(result.status()).isEqualTo(Status.RESOLVED);
    }

    @Test
    void statusChangePreservesDetails() {
        when(tickets.findById(7L)).thenReturn(Optional.of(ticket));
        TicketResponse result = service.changeStatus(7, Status.RESOLVED);
        assertThat(result.status()).isEqualTo(Status.RESOLVED);
        assertThat(result.title()).isEqualTo("VPN");
        assertThat(result.description()).isEqualTo("Timeout");
        assertThat(result.priority()).isEqualTo(Priority.HIGH);
    }

    @Test
    void deletesTheRequestedEntity() {
        when(tickets.findById(7L)).thenReturn(Optional.of(ticket));
        service.delete(7);
        verify(tickets).delete(ticket);
    }

    @Test
    void missingTicketCannotBeDeleted() {
        when(tickets.findById(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete(7)).isInstanceOf(TicketNotFoundException.class);
        verify(tickets, never()).delete(any());
    }
}
