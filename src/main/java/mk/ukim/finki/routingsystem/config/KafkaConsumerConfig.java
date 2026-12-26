package mk.ukim.finki.routingsystem.config;

import lombok.extern.slf4j.Slf4j;
import mk.ukim.finki.routingsystem.model.exceptions.DocumentNotFoundException;
import mk.ukim.finki.routingsystem.notification.InvalidEventException;
import mk.ukim.finki.routingsystem.outbox.OutboxRelay;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.time.Duration;

/**
 * Decides what happens when a Kafka listener throws.
 */
@Slf4j
@Configuration
public class KafkaConsumerConfig {

  static final String DEAD_LETTER_TOPIC = OutboxRelay.TOPIC + "-dlt";

  /**
   * Would the same event work later, without changing anything?
   * Yes (the database is down): try again every 5 seconds until it works.
   * No (the event can't be read): keep it in the dead-letter topic and go on with the next one.
   */
  @Bean
  DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<?, ?> kafkaTemplate) {
    // -1: let Kafka choose the partition, because the two topics have different numbers of partitions.
    DeadLetterPublishingRecoverer deadLetters = new DeadLetterPublishingRecoverer(kafkaTemplate,
            (record, exception) -> new TopicPartition(DEAD_LETTER_TOPIC, -1));

    DefaultErrorHandler handler = new DefaultErrorHandler((record, exception) -> {
      // Throws if Kafka doesn't confirm. The bookmark then stays, and the event is not lost.
      deadLetters.accept(record, exception);
      log.error("Event moved to {}: partition {}, offset {}, key {}",
              DEAD_LETTER_TOPIC, record.partition(), record.offset(), record.key(), exception);
    }, new FixedBackOff(5000L, FixedBackOff.UNLIMITED_ATTEMPTS));

    handler.addNotRetryableExceptions(InvalidEventException.class, DocumentNotFoundException.class);
    return handler;
  }

  /** Kept for 30 days instead of Kafka's default 7, so people have time to fix the cause. */
  @Bean
  @ConditionalOnProperty("app.notifications.consumer.enabled")
  NewTopic deadLetterTopic() {
    return TopicBuilder.name(DEAD_LETTER_TOPIC)
            .partitions(1)
            .replicas(1)
            .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(Duration.ofDays(30).toMillis()))
            .build();
  }
}
