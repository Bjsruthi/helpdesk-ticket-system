package com.example.helpdesk.repository;

import com.example.helpdesk.entity.*;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    @Query("""
            select t from Ticket t
            where (:status is null or t.status = :status)
              and (:priority is null or t.priority = :priority)
            order by t.id
            """)
    List<Ticket> filter(Status status, Priority priority);
}
