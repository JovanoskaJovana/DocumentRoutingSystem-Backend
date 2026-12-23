package mk.ukim.finki.routingsystem.notification;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import mk.ukim.finki.routingsystem.model.Employee;

import java.time.LocalDateTime;

/**
 * A message shown to an employee inside Flowdesk.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private Employee recipient;

  @Column(nullable = false, columnDefinition = "text")
  private String message;

  @Column(nullable = false)
  private LocalDateTime createdAt;

  public Notification(Employee recipient, String message, LocalDateTime createdAt) {
    this.recipient = recipient;
    this.message = message;
    this.createdAt = createdAt;
  }
}
