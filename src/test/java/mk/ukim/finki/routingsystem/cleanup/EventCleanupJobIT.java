package mk.ukim.finki.routingsystem.cleanup;

import mk.ukim.finki.routingsystem.notification.ProcessedEvent;
import mk.ukim.finki.routingsystem.notification.ProcessedEventRepository;
import mk.ukim.finki.routingsystem.outbox.OutboxEvent;
import mk.ukim.finki.routingsystem.outbox.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The cleanup deletes what is finished, not what is old.
 */
@SpringBootTest
@Testcontainers
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false",
        "jwt.secret=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtMTIzNDU2Nzg=",
        "jwt.expiration=3600000"
})
class EventCleanupJobIT {

  private static final LocalDateTime OLD = LocalDateTime.now().minusDays(31);
  private static final LocalDateTime RECENT = LocalDateTime.now().minusDays(29);

  @Container
  @ServiceConnection
  static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

  @Autowired
  private EventCleanupJob job;
  @Autowired
  private OutboxEventRepository outboxEventRepository;
  @Autowired
  private ProcessedEventRepository processedEventRepository;

  @Test
  void deletesOnlyOldSentEventsFromTheOutbox() {
    Long oldSent = outboxEvent(OLD, OLD);
    Long recentlySent = outboxEvent(RECENT, RECENT);
    Long oldUnsent = outboxEvent(OLD, null);

    job.deleteFinishedEvents();

    assertThat(outboxEventRepository.existsById(oldSent)).isFalse();
    assertThat(outboxEventRepository.existsById(recentlySent)).isTrue();
    assertThat(outboxEventRepository.existsById(oldUnsent)).isTrue();
  }

  @Test
  void deletesOnlyOldProcessedEvents() {
    UUID old = processedEvent(OLD);
    UUID recent = processedEvent(RECENT);

    job.deleteFinishedEvents();

    assertThat(processedEventRepository.existsById(old)).isFalse();
    assertThat(processedEventRepository.existsById(recent)).isTrue();
  }

  private Long outboxEvent(LocalDateTime createdAt, LocalDateTime sentAt) {
    OutboxEvent event = new OutboxEvent(UUID.randomUUID(), "42", "{}", createdAt);
    event.markSent(sentAt);
    return outboxEventRepository.save(event).getId();
  }

  private UUID processedEvent(LocalDateTime processedAt) {
    return processedEventRepository.save(new ProcessedEvent(UUID.randomUUID(), processedAt)).getEventId();
  }
}
