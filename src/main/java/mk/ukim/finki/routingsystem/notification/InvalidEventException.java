package mk.ukim.finki.routingsystem.notification;

/**
 * The message is not an event we can read. Trying again would never help.
 */
public class InvalidEventException extends RuntimeException {

  public InvalidEventException(String message, Throwable cause) {
    super(message, cause);
  }
}
