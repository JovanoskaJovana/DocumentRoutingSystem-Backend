package mk.ukim.finki.routingsystem.notification;

import lombok.extern.slf4j.Slf4j;
import mk.ukim.finki.routingsystem.outbox.OutboxRelay;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.ListOffsetsResult.ListOffsetsResultInfo;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

/**
 * Logs how many events the notification consumer still has to read, per partition.
 * It asks Kafka and not the consumer, because a consumer that has stopped can't report that it is behind.
 */
@Slf4j
@Component
@ConditionalOnProperty("app.notifications.lag-monitor.enabled")
public class NotificationLagMonitor implements DisposableBean {

  private static final int TIMEOUT_SECONDS = 10;

  private final Admin admin;
  private final LagTrend trend = new LagTrend();
  private Map<Integer, Long> lastLogged = Map.of();

  public NotificationLagMonitor(KafkaAdmin kafkaAdmin) {
    this.admin = Admin.create(kafkaAdmin.getConfigurationProperties());
  }

  @Scheduled(fixedDelay = 10, timeUnit = TimeUnit.SECONDS)
  public void check() {
    Map<Integer, Long> lagByPartition;
    try {
      lagByPartition = measure();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return;
    } catch (Exception e) {
      // Unknown is not zero: say that nobody knows the lag instead of reporting 0.
      log.warn("Notification lag is unknown, Kafka did not answer", e);
      return;
    }

    long total = lagByPartition.values().stream().mapToLong(Long::longValue).sum();
    if (trend.isGrowing(total)) {
      log.warn("Notification lag keeps GROWING: {} events waiting, by partition {}", total, lagByPartition);
    } else if (!lagByPartition.equals(lastLogged)) {
      log.info("Notification lag: {} events waiting, by partition {}", total, lagByPartition);
    }
    lastLogged = lagByPartition;
  }

  /** Lag = the end of the partition minus the group's bookmark. */
  private Map<Integer, Long> measure() throws Exception {
    List<TopicPartition> partitions = admin.describeTopics(List.of(OutboxRelay.TOPIC)).allTopicNames()
            .get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .get(OutboxRelay.TOPIC).partitions().stream()
            .map(info -> new TopicPartition(OutboxRelay.TOPIC, info.partition()))
            .toList();

    Map<TopicPartition, OffsetAndMetadata> bookmarks = admin.listConsumerGroupOffsets(NotificationConsumer.GROUP)
            .partitionsToOffsetAndMetadata().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
    Map<TopicPartition, ListOffsetsResultInfo> starts = offsets(partitions, OffsetSpec.earliest());
    Map<TopicPartition, ListOffsetsResultInfo> ends = offsets(partitions, OffsetSpec.latest());

    Map<Integer, Long> lag = new TreeMap<>();
    for (TopicPartition partition : partitions) {
      OffsetAndMetadata bookmark = bookmarks.get(partition);
      long start = starts.get(partition).offset();
      // Without a bookmark, or when Kafka already deleted the events behind it, reading starts at the oldest event.
      long position = bookmark == null ? start : Math.max(bookmark.offset(), start);
      lag.put(partition.partition(), ends.get(partition).offset() - position);
    }
    return lag;
  }

  private Map<TopicPartition, ListOffsetsResultInfo> offsets(List<TopicPartition> partitions, OffsetSpec spec)
          throws Exception {
    Map<TopicPartition, OffsetSpec> request = new HashMap<>();
    partitions.forEach(partition -> request.put(partition, spec));
    return admin.listOffsets(request).all().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
  }

  @Override
  public void destroy() {
    admin.close(Duration.ofSeconds(5));
  }
}
