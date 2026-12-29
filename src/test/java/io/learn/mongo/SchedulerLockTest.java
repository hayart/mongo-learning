package io.learn.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import io.learn.mongo.domain.SpreadHeader;
import io.learn.mongo.domain.SpreadHeaderRepository;
import io.learn.mongo.domain.SpreadStatus;
import io.learn.mongo.outbox.OutboxEvent;
import io.learn.mongo.outbox.OutboxEventRepository;
import io.learn.mongo.service.SpreadService;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The scheduled job's logic, and the Mongo-backed lock that keeps two service instances from running it together. */
class SchedulerLockTest extends AbstractMongoTest {

    @Autowired
    SpreadService service;
    @Autowired
    SpreadHeaderRepository headers;
    @Autowired
    OutboxEventRepository outbox;
    @Autowired
    LockProvider lockProvider;

    @Test
    @DisplayName("closeExpired: only ACTIVE headers past effectiveTo are closed, and an event is queued")
    void closesExpiredHeaders() {
        LocalDateTime now = LocalDateTime.now();
        SpreadHeader expired = headers.save(new SpreadHeader("old", "RETAIL", "CASH", SpreadStatus.ACTIVE, now.minusHours(1)));
        SpreadHeader current = headers.save(new SpreadHeader("new", "RETAIL", "CASH", SpreadStatus.ACTIVE, now.plusDays(1)));
        SpreadHeader draft = headers.save(new SpreadHeader("draft", "RETAIL", "CASH", SpreadStatus.DRAFT, now.minusHours(1)));

        int closed = service.closeExpired(now);

        assertThat(closed).isEqualTo(1);
        assertThat(headers.findById(expired.getId()).orElseThrow().getStatus()).isEqualTo(SpreadStatus.CLOSED);
        assertThat(headers.findById(current.getId()).orElseThrow().getStatus()).isEqualTo(SpreadStatus.ACTIVE);
        assertThat(headers.findById(draft.getId()).orElseThrow().getStatus()).isEqualTo(SpreadStatus.DRAFT);
        assertThat(outbox.findAll()).extracting(OutboxEvent::getType).containsExactly("HEADER_CLOSED");
    }

    @Test
    @DisplayName("lock: the second instance cannot take a lock that is held; it can after release")
    void secondInstanceIsRefused() {
        LockConfiguration config = new LockConfiguration(Instant.now(), "closeExpiredHeaders-test",
                Duration.ofMinutes(1), Duration.ZERO);

        var first = lockProvider.lock(config);                    // instance A
        var second = lockProvider.lock(config);                   // instance B at the same time

        assertThat(first).isPresent();
        assertThat(second).as("B must be refused while A holds the lock").isEmpty();

        first.ifPresent(SimpleLock::unlock);
        assertThat(lockProvider.lock(config)).as("free again after unlock").isPresent();
        // mongosh:  db.shedLock.find()
    }
}
