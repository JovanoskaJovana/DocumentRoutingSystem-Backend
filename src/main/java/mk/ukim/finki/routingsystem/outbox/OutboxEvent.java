package mk.ukim.finki.routingsystem.outbox;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * An event that must reach Kafka. Saved in the same transaction as the change it describes,
 * so the change and the event are stored together or not at all.
 */
@Entity
@Table(name = "outbox_event")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxEvent {

  /** Grows with every row, so the relay can send events in the order they were saved. */
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** Travels with the event, so a consumer can recognise an event it has already handled. */
  @Column(nullable = false, unique = true, updatable = false)
  private UUID eventId;

  /** The Kafka key: the document ID, so all events of one document stay in order. */
  @Column(nullable = false, updatable = false)
  private String eventKey;

  @Column(nullable = false, updatable = false, columnDefinition = "text")
  private String payload;

  @Column(nullable = false, updatable = false)
  private LocalDateTime createdAt;

  /** Empty until Kafka has confirmed the event. */
  private LocalDateTime sentAt;

  public OutboxEvent(UUID eventId, String eventKey, String payload, LocalDateTime createdAt) {
    this.eventId = eventId;
    this.eventKey = eventKey;
    this.payload = payload;
    this.createdAt = createdAt;
  }

  public void markSent(LocalDateTime sentAt) {
    this.sentAt = sentAt;
  }
}
