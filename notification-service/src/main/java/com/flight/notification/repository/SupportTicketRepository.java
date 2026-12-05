package com.flight.notification.repository;

import com.flight.notification.entity.SupportTicket;
import com.flight.notification.entity.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface SupportTicketRepository extends JpaRepository<SupportTicket, Long> {

    Optional<SupportTicket> findByTicketReference(String ticketReference);

    boolean existsByTicketReference(String ticketReference);

    List<SupportTicket> findByUserIdOrderByCreatedAtDesc(Long userId);

    /**
     * Duplicate-submission guard: the same customer re-sending an identical subject
     * while an earlier ticket is still active.
     */
    List<SupportTicket> findByUserIdAndSubjectIgnoreCaseAndStatusIn(Long userId, String subject, Collection<TicketStatus> statuses);

    /**
     * Support console listing. Filters never pass null, they pass sentinel values
     * ("%" for the search pattern and "*" for "any value"), so the statement stays a
     * single validated JPQL query instead of dynamically concatenated SQL.
     */
    @Query(value = "SELECT t FROM SupportTicket t WHERE "
            + "(:searchPattern = '%' OR LOWER(t.subject) LIKE :searchPattern OR LOWER(t.ticketReference) LIKE :searchPattern "
            + " OR LOWER(t.customerName) LIKE :searchPattern OR LOWER(t.customerEmail) LIKE :searchPattern "
            + " OR LOWER(COALESCE(t.bookingReference, '')) LIKE :searchPattern) "
            + "AND (:status = '*' OR CAST(t.status AS string) = :status) "
            + "AND (:priority = '*' OR CAST(t.priority AS string) = :priority) "
            + "AND (:category = '*' OR CAST(t.category AS string) = :category) "
            + "AND (:assignedAgentId <= 0 OR t.assignedAgentId = :assignedAgentId) "
            + "AND (:unassignedOnly = FALSE OR t.assignedAgentId IS NULL)",
            countQuery = "SELECT COUNT(t) FROM SupportTicket t WHERE "
                    + "(:searchPattern = '%' OR LOWER(t.subject) LIKE :searchPattern OR LOWER(t.ticketReference) LIKE :searchPattern "
                    + " OR LOWER(t.customerName) LIKE :searchPattern OR LOWER(t.customerEmail) LIKE :searchPattern "
                    + " OR LOWER(COALESCE(t.bookingReference, '')) LIKE :searchPattern) "
                    + "AND (:status = '*' OR CAST(t.status AS string) = :status) "
                    + "AND (:priority = '*' OR CAST(t.priority AS string) = :priority) "
                    + "AND (:category = '*' OR CAST(t.category AS string) = :category) "
                    + "AND (:assignedAgentId <= 0 OR t.assignedAgentId = :assignedAgentId) "
                    + "AND (:unassignedOnly = FALSE OR t.assignedAgentId IS NULL)")
    Page<SupportTicket> searchForSupport(@Param("searchPattern") String searchPattern,
                                         @Param("status") String status,
                                         @Param("priority") String priority,
                                         @Param("category") String category,
                                         @Param("assignedAgentId") Long assignedAgentId,
                                         @Param("unassignedOnly") boolean unassignedOnly,
                                         Pageable pageable);

    long countByStatus(TicketStatus status);

    long countByAssignedAgentId(Long assignedAgentId);

    long countByAssignedAgentIdIsNull();

    @Query("SELECT t.status, COUNT(t) FROM SupportTicket t GROUP BY t.status")
    List<Object[]> countGroupedByStatus();
}
