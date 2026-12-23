package mk.ukim.finki.routingsystem.notification;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * An event this consumer has already handled. The event ID is the primary key,
 * so the database itself refuses to record the same event twice.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProcessedEvent {

  @Id
  private UUID eventId;

  @Column(nullable = false)
  private LocalDateTime processedAt;

  public ProcessedEvent(UUID eventId, LocalDateTime processedAt) {
    this.eventId = eventId;
    this.processedAt = processedAt;
  }
}
