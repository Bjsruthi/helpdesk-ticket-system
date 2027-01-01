package com.example.helpdesk.service;

import com.example.helpdesk.dto.TicketRequest;
import com.example.helpdesk.dto.TicketResponse;
import com.example.helpdesk.entity.*;
import com.example.helpdesk.exception.TicketNotFoundException;
import com.example.helpdesk.repository.TicketRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class TicketService {
    private final TicketRepository tickets;

    public TicketService(TicketRepository tickets) {
        this.tickets = tickets;
    }

    public TicketResponse create(TicketRequest request) {
        Ticket ticket = new Ticket(request.title(), request.description(), request.priority());
        if (request.status() != null) {
            ticket.changeStatus(request.status());
        }
        return TicketResponse.from(tickets.saveAndFlush(ticket));
    }

    @Transactional(readOnly = true)
    public List<TicketResponse> list(Status status, Priority priority) {
        return tickets.filter(status, priority).stream().map(TicketResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public TicketResponse get(long id) {
        return TicketResponse.from(find(id));
    }

    public TicketResponse update(long id, TicketRequest request) {
        Ticket ticket = find(id);
        ticket.updateDetails(request.title(), request.description(), request.priority());
        if (request.status() != null) {
            ticket.changeStatus(request.status());
        }
        tickets.flush();
        return TicketResponse.from(ticket);
    }

    public TicketResponse changeStatus(long id, Status status) {
        Ticket ticket = find(id);
        ticket.changeStatus(status);
        tickets.flush();
        return TicketResponse.from(ticket);
    }

    public void delete(long id) {
        tickets.delete(find(id));
    }

    private Ticket find(long id) {
        return tickets.findById(id).orElseThrow(() -> new TicketNotFoundException(id));
    }
}
