package mk.ukim.finki.routingsystem.cleanup;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import mk.ukim.finki.routingsystem.notification.ProcessedEventRepository;
import mk.ukim.finki.routingsystem.outbox.OutboxEventRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

/**
 * Deletes event rows that are finished, so the two event tables don't grow forever.
 * Runs one minute after the start and then once a day.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EventCleanupJob {

  /**
   * Must stay longer than Kafka keeps events (7 days by default). If a handled event were forgotten
   * while Kafka still has it, a replay would create the same notification again.
   */
  static final int KEEP_DAYS = 30;

  private final OutboxEventRepository outboxEventRepository;
  private final ProcessedEventRepository processedEventRepository;

  @Scheduled(initialDelay = 1, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
  public void deleteFinishedEvents() {
    LocalDateTime cutoff = LocalDateTime.now().minusDays(KEEP_DAYS);

    int sent = outboxEventRepository.deleteSentBefore(cutoff);
    int processed = processedEventRepository.deleteProcessedBefore(cutoff);
    log.info("Event cleanup: deleted {} sent and {} processed events older than {} days", sent, processed, KEEP_DAYS);
  }
}
