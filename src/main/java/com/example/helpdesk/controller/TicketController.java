package com.example.helpdesk.controller;

import com.example.helpdesk.dto.*;
import com.example.helpdesk.entity.Priority;
import com.example.helpdesk.entity.Status;
import com.example.helpdesk.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tickets")
@Tag(name = "Tickets")
public class TicketController {
    private final TicketService service;

    public TicketController(TicketService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a ticket", description = "Status defaults to OPEN.")
    public ResponseEntity<TicketResponse> create(@Valid @RequestBody TicketRequest request) {
        TicketResponse ticket = service.create(request);
        return ResponseEntity.created(URI.create("/api/tickets/" + ticket.id())).body(ticket);
    }

    @GetMapping
    @Operation(summary = "List tickets matching all supplied filters")
    public List<TicketResponse> list(@RequestParam(required = false) Status status,
                                     @RequestParam(required = false) Priority priority) {
        return service.list(status, priority);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a ticket by ID")
    public TicketResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace ticket details", description = "Omit status to keep its current value.")
    public TicketResponse update(@PathVariable long id, @Valid @RequestBody TicketRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Change only the ticket status")
    public TicketResponse changeStatus(@PathVariable long id, @Valid @RequestBody StatusRequest request) {
        return service.changeStatus(id, request.status());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a ticket")
    public void delete(@PathVariable long id) {
        service.delete(id);
    }
}
