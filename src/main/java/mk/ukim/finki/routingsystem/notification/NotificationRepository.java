package mk.ukim.finki.routingsystem.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Repository for managing {@link Notification} entities.
 */
public interface NotificationRepository extends JpaRepository<Notification, Long> {

  List<Notification> findByRecipient_IdOrderById(Long recipientId);
}
