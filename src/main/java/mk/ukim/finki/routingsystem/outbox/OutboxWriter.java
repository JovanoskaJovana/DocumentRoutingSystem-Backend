package mk.ukim.finki.routingsystem.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import mk.ukim.finki.routingsystem.model.enumerations.DocumentStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Saves events to the outbox. It never talks to Kafka; {@link OutboxRelay} does.
 */
@Component
@RequiredArgsConstructor
public class OutboxWriter {

  private final OutboxEventRepository outboxEventRepository;
  private final ObjectMapper objectMapper;

  /**
   * Saves a "document decided" event as part of the caller's transaction.
   * MANDATORY: without a transaction around it this throws, because the event could then be saved without the decision.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void documentDecided(Long documentId, Long companyId, Long employeeId, DocumentStatus decision) {
    UUID eventId = UUID.randomUUID();
    LocalDateTime now = LocalDateTime.now();

    String payload = toJson(new DocumentDecidedMessage(eventId, documentId, companyId, employeeId, decision, now));
    outboxEventRepository.save(new OutboxEvent(eventId, documentId.toString(), payload, now));
  }

  private String toJson(DocumentDecidedMessage message) {
    try {
      return objectMapper.writeValueAsString(message);
    } catch (JsonProcessingException e) {
      // Unchecked on purpose: a checked exception would let the decision commit without its event.
      throw new IllegalStateException("Could not write the event for document " + message.documentId(), e);
    }
  }
}
