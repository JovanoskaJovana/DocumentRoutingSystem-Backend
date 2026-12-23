package mk.ukim.finki.routingsystem.outbox;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Repository for managing {@link OutboxEvent} entities.
 */
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

  /** The oldest events that Kafka has not confirmed yet, at most 100 at a time. */
  List<OutboxEvent> findTop100BySentAtIsNullOrderById();
}
