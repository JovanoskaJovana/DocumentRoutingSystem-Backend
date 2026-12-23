package mk.ukim.finki.routingsystem.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mk.ukim.finki.routingsystem.model.documentEntities.Document;
import mk.ukim.finki.routingsystem.model.exceptions.DocumentNotFoundException;
import mk.ukim.finki.routingsystem.outbox.DocumentDecidedMessage;
import mk.ukim.finki.routingsystem.repository.DocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Creates notifications from document events, once per event even if Kafka delivers it twice.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

  private final ProcessedEventRepository processedEventRepository;
  private final NotificationRepository notificationRepository;
  private final DocumentRepository documentRepository;

  /**
   * Records the event ID and saves the notification in one transaction: both or neither.
   * If two consumers handle the same event at once, both can pass the check, but the primary key
   * lets only one commit. The other rolls back, tries again and then skips the event.
   */
  @Transactional
  public void notifyUploader(DocumentDecidedMessage event) {
    if (processedEventRepository.existsById(event.eventId())) {
      log.info("Event {} was already handled, skipping", event.eventId());
      return;
    }
    processedEventRepository.save(new ProcessedEvent(event.eventId(), LocalDateTime.now()));

    Document document = documentRepository.findById(event.documentId())
            .orElseThrow(() -> new DocumentNotFoundException("Document not found."));

    String message = "Your document \"" + document.getTitle() + "\" was "
            + event.decision().name().toLowerCase() + ".";
    notificationRepository.save(new Notification(document.getUploadedByEmployee(), message, LocalDateTime.now()));
    log.info("Event {} handled: notification saved for document {}", event.eventId(), event.documentId());
  }
}
