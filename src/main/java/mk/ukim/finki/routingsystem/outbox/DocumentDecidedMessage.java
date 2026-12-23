package mk.ukim.finki.routingsystem.outbox;

import mk.ukim.finki.routingsystem.model.enumerations.DocumentStatus;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * What other systems receive from Kafka when a document is approved or rejected.
 */
public record DocumentDecidedMessage(
        UUID eventId,
        Long documentId,
        Long companyId,
        Long decidedByEmployeeId,
        DocumentStatus decision,
        LocalDateTime decidedAt
) {
}
