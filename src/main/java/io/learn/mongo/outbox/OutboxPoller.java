package io.learn.mongo.outbox;

import java.time.Duration;
import java.time.LocalDateTime;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Same algorithm as fx-settings' OutboxPollerService: every 5s send PENDING rows, retry failures with
 * exponential backoff (2^n * 5 seconds), give up after max retries (status FAILED).
 * The @SchedulerLock is an addition: with 2 instances only one drains the outbox, so no duplicates.
 */
@Service
public class OutboxPoller {

    private static final Logger log = LoggerFactory.getLogger(OutboxPoller.class);

    private final OutboxEventRepository repository;
    private final MessageSender sender;
    private final int maxRetries;

    public OutboxPoller(OutboxEventRepository repository, MessageSender sender,
                        @Value("${demo.outbox.max-retries}") int maxRetries) {
        this.repository = repository;
        this.sender = sender;
        this.maxRetries = maxRetries;
    }

    @Scheduled(fixedDelay = 5_000)
    @SchedulerLock(name = "outboxPoller", lockAtMostFor = "30s")
    public void drain() {
        drain(LocalDateTime.now());
    }

    /** "now" is a parameter so tests can move time forward instead of sleeping. */
    public void drain(LocalDateTime now) {
        for (OutboxEvent event : repository.findByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING)) {
            if (isEligible(event, now)) {
                attempt(event, now);
            }
        }
    }

    static boolean isEligible(OutboxEvent event, LocalDateTime now) {
        if (event.getRetryCount() == 0) {
            return true;
        }
        LocalDateTime last = event.getLastAttemptAt() != null ? event.getLastAttemptAt() : event.getCreatedAt();
        return Duration.between(last, now).getSeconds() >= requiredDelaySeconds(event.getRetryCount());
    }

    static long requiredDelaySeconds(int retryCount) {
        return (long) Math.pow(2, retryCount) * 5;
    }

    private void attempt(OutboxEvent event, LocalDateTime now) {
        try {
            sender.send(event.getTarget(), event.getPayload());
            event.setStatus(OutboxStatus.SENT);
            event.setProcessedAt(now);
        } catch (Exception e) {
            event.setRetryCount(event.getRetryCount() + 1);
            event.setLastAttemptAt(now);
            event.setErrorMessage(e.getMessage());
            if (event.getRetryCount() >= maxRetries) {
                event.setStatus(OutboxStatus.FAILED);
                log.error("Outbox {} FAILED after {} attempts: {}", event.getId(), event.getRetryCount(), e.getMessage());
            } else {
                log.warn("Outbox {} retry {}/{}, next in {}s", event.getId(), event.getRetryCount(), maxRetries,
                        requiredDelaySeconds(event.getRetryCount()));
            }
        }
        repository.save(event);
    }
}
