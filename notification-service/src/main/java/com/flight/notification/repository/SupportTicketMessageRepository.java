package com.flight.notification.repository;

import com.flight.notification.entity.SupportTicketMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface SupportTicketMessageRepository extends JpaRepository<SupportTicketMessage, Long> {

    List<SupportTicketMessage> findByTicketIdOrderByCreatedAtAscIdAsc(Long ticketId);

    long countByTicketIdAndInternalNoteFalse(Long ticketId);

    /** Batched public-message counts for a page of tickets (avoids one query per row). */
    @Query("SELECT m.ticket.id, COUNT(m) FROM SupportTicketMessage m "
            + "WHERE m.ticket.id IN :ticketIds AND m.internalNote = FALSE GROUP BY m.ticket.id")
    List<Object[]> countPublicMessagesByTicketIds(@Param("ticketIds") Collection<Long> ticketIds);
}
