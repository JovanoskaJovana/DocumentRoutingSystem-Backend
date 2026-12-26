package mk.ukim.finki.routingsystem.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Repository for managing {@link ProcessedEvent} entities.
 */
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {

  /** @return how many rows were deleted */
  @Transactional
  @Modifying
  @Query("delete from ProcessedEvent e where e.processedAt < :cutoff")
  int deleteProcessedBefore(LocalDateTime cutoff);
}
