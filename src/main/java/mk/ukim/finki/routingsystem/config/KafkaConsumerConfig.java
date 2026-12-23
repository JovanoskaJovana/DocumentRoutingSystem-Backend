package mk.ukim.finki.routingsystem.config;

import mk.ukim.finki.routingsystem.model.exceptions.DocumentNotFoundException;
import mk.ukim.finki.routingsystem.notification.InvalidEventException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Decides what happens when a Kafka listener throws.
 */
@Configuration
public class KafkaConsumerConfig {

  /**
   * Spring's default gives up after 10 quick attempts, so a short database outage would lose events.
   * Here an event is retried every 5 seconds until it works. Events that can never work
   * are logged as errors and skipped, so they don't block the ones behind them.
   */
  @Bean
  DefaultErrorHandler kafkaErrorHandler() {
    DefaultErrorHandler handler = new DefaultErrorHandler(new FixedBackOff(5000L, FixedBackOff.UNLIMITED_ATTEMPTS));
    handler.addNotRetryableExceptions(InvalidEventException.class, DocumentNotFoundException.class);
    return handler;
  }
}
