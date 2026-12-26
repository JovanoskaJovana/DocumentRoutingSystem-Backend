package mk.ukim.finki.routingsystem.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Repository for managing {@link OutboxEvent} entities.
 */
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

  /** The oldest events that Kafka has not confirmed yet, at most 100 at a time. */
  List<OutboxEvent> findTop100BySentAtIsNullOrderById();

  /**
   * Deletes events that were sent before the cutoff. Unsent events never match, however old they are:
   * their sentAt is null, and comparing null with a date is never true.
   *
   * @return how many rows were deleted
   */
  @Transactional
  @Modifying
  @Query("delete from OutboxEvent e where e.sentAt < :cutoff")
  int deleteSentBefore(LocalDateTime cutoff);
}
