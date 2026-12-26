package mk.ukim.finki.routingsystem.notification;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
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

  static final String GROUP = "notifications";

  private final NotificationService notificationService;
  private final ObjectMapper objectMapper;

  @KafkaListener(
          topics = OutboxRelay.TOPIC,
          groupId = GROUP,
          autoStartup = "${app.notifications.consumer.enabled:false}",
          // A group without a bookmark starts from the oldest event instead of missing earlier ones.
          properties = "auto.offset.reset=earliest")
  public void onDocumentEvent(String payload) {
    notificationService.notifyUploader(parse(payload));
  }

  private DocumentDecidedMessage parse(String payload) {
    try {
      return objectMapper.readValue(payload, DocumentDecidedMessage.class);
    } catch (JacksonException e) {
      throw new InvalidEventException("Not a document event", e);
    }
  }
}
