package mk.ukim.finki.routingsystem.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Plain unit test: no Spring, database or Kafka.
 */
class NotificationConsumerTest {

  private final NotificationService service = mock(NotificationService.class);
  private final NotificationConsumer consumer = new NotificationConsumer(service, new ObjectMapper());

  @Test
  void aMessageThatIsNotAnEventIsRefused() {
    assertThatThrownBy(() -> consumer.onDocumentEvent("HELLO FROM FLOWDESK"))
            .isInstanceOf(InvalidEventException.class);
    verifyNoInteractions(service);
  }
}
