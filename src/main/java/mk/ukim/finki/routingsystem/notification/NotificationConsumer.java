package mk.ukim.finki.routingsystem.notification;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import mk.ukim.finki.routingsystem.outbox.DocumentDecidedMessage;
import mk.ukim.finki.routingsystem.outbox.OutboxRelay;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Reads document events from Kafka. The bookmark moves only after this method returns normally.
 * The work is in {@link NotificationService}, a separate bean, so its @Transactional goes through the proxy.
 */
@Component
@RequiredArgsConstructor
public class NotificationConsumer {

  private final NotificationService notificationService;
  private final ObjectMapper objectMapper;

  @KafkaListener(
          topics = OutboxRelay.TOPIC,
          groupId = "notifications",
          autoStartup = "${app.notifications.consumer.enabled:false}",
          // A group without a bookmark starts from the oldest event instead of missing earlier ones.
          properties = "auto.offset.reset=earliest")
  public void onDocumentEvent(String payload) {
    notificationService.notifyUploader(parse(payload));
  }

  private DocumentDecidedMessage parse(String payload) {
    try {
      return objectMapper.readValue(payload, DocumentDecidedMessage.class);
    } catch (JsonProcessingException e) {
      throw new InvalidEventException("Not a document event", e);
    }
  }
}
