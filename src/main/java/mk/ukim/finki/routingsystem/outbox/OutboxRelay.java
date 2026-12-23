package mk.ukim.finki.routingsystem.outbox;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * Sends saved outbox events to Kafka and marks each one as sent after Kafka confirms it.
 * A crash between those two steps sends the event again: never lost, sometimes twice.
 * Not @Transactional on purpose: a slow Kafka must not hold a database connection.
 * Assumes one running instance; two would send the same events twice.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty("app.outbox.relay.enabled")
public class OutboxRelay {

  public static final String TOPIC = "document-events";

  private final OutboxEventRepository outboxEventRepository;
  private final KafkaTemplate<String, String> kafkaTemplate;

  @Scheduled(fixedDelay = 1000)
  public void sendPending() {
    for (OutboxEvent event : outboxEventRepository.findTop100BySentAtIsNullOrderById()) {
      try {
        kafkaTemplate.send(TOPIC, event.getEventKey(), event.getPayload()).get(10, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      } catch (Exception e) {
        // Stop here instead of skipping ahead, so events stay in order. The next run tries again.
        log.warn("Outbox event {} was not confirmed by Kafka, will retry", event.getEventId(), e);
        return;
      }

      event.markSent(LocalDateTime.now());
      outboxEventRepository.save(event);
      log.info("Outbox event {} sent for document {}", event.getEventId(), event.getEventKey());
    }
  }
}
