package mk.ukim.finki.routingsystem.outbox;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * The relay marks an event as sent only after Kafka confirms it. Plain unit test: no Spring, database or Kafka.
 */
@SuppressWarnings("unchecked")
class OutboxRelayTest {

  private final OutboxEventRepository repository = mock(OutboxEventRepository.class);
  private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
  private final OutboxRelay relay = new OutboxRelay(repository, kafka);

  private final OutboxEvent first = event("42");
  private final OutboxEvent second = event("43");

  @BeforeEach
  void setUp() {
    when(repository.findTop100BySentAtIsNullOrderById()).thenReturn(List.of(first, second));
  }

  @Test
  void marksEventsAsSentAfterKafkaConfirms() {
    when(kafka.send(any(), any(), any())).thenReturn(CompletableFuture.completedFuture(null));

    relay.sendPending();

    assertThat(first.getSentAt()).isNotNull();
    assertThat(second.getSentAt()).isNotNull();
    verify(kafka).send(OutboxRelay.TOPIC, "42", first.getPayload());
  }

  @Test
  void keepsEventsUnsentAndInOrderWhenKafkaFails() {
    when(kafka.send(any(), any(), any()))
            .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Kafka is down")));

    relay.sendPending();

    assertThat(first.getSentAt()).isNull();
    verify(kafka, never()).send(OutboxRelay.TOPIC, "43", second.getPayload());
    verify(repository, never()).save(any());
  }

  private static OutboxEvent event(String key) {
    return new OutboxEvent(UUID.randomUUID(), key, "{\"documentId\":" + key + "}", LocalDateTime.now());
  }
}
