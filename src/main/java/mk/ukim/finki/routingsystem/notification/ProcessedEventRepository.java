package mk.ukim.finki.routingsystem.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

/**
 * Repository for managing {@link ProcessedEvent} entities.
 */
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {
}
