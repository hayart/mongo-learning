package io.learn.mongo.service;

import java.time.LocalDateTime;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs every minute. The lock (stored in Mongo) makes sure only ONE service instance does the work. */
@Component
public class ExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(ExpiryScheduler.class);

    private final SpreadService service;

    public ExpiryScheduler(SpreadService service) {
        this.service = service;
    }

    @Scheduled(cron = "0 * * * * *")
    @SchedulerLock(name = "closeExpiredHeaders", lockAtMostFor = "50s", lockAtLeastFor = "10s")
    public void closeExpired() {
        int closed = service.closeExpired(LocalDateTime.now());
        log.info("closeExpired: {} header(s) closed", closed);
    }
}
