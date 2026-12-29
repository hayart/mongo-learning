package io.learn.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

import io.learn.mongo.outbox.MessageSender;
import io.learn.mongo.outbox.OutboxEvent;
import io.learn.mongo.outbox.OutboxEventRepository;
import io.learn.mongo.outbox.OutboxPoller;
import io.learn.mongo.outbox.OutboxService;
import io.learn.mongo.outbox.OutboxStatus;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** The poller sends PENDING rows, retries with growing delays, and gives up after max-retries (3 in tests). */
class OutboxPollerTest extends AbstractMongoTest {

    @Autowired
    OutboxPoller poller;
    @Autowired
    OutboxService outboxService;
    @Autowired
    OutboxEventRepository repository;
    @MockitoBean
    MessageSender sender;

    @BeforeEach
    void resetSender() {
        reset(sender);
    }

    private OutboxEvent pending() {
        return outboxService.enqueue("TEST", "spread.events", Map.of("k", "v"));
    }

    private OutboxEvent reload(OutboxEvent e) {
        return repository.findById(e.getId()).orElseThrow();
    }

    @Test
    @DisplayName("success: PENDING -> SENT")
    void sent() throws Exception {
        OutboxEvent event = pending();

        poller.drain(LocalDateTime.now());

        verify(sender).send("spread.events", "{\"k\":\"v\"}");
        assertThat(reload(event).getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(reload(event).getProcessedAt()).isNotNull();
    }

    @Test
    @DisplayName("failure: stays PENDING, retryCount grows, and the next try waits 2^n * 5 seconds")
    void retryWithBackoff() throws Exception {
        OutboxEvent event = pending();
        doThrow(new RuntimeException("broker down")).when(sender).send(anyString(), anyString());
        LocalDateTime t0 = LocalDateTime.now();

        poller.drain(t0);                                                   // attempt 1 fails
        assertThat(reload(event).getRetryCount()).isEqualTo(1);
        assertThat(reload(event).getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(reload(event).getErrorMessage()).isEqualTo("broker down");

        poller.drain(t0.plusSeconds(5));                                    // too early: needs 2^1*5 = 10s
        assertThat(reload(event).getRetryCount()).isEqualTo(1);

        poller.drain(t0.plusSeconds(10));                                   // now it is allowed
        assertThat(reload(event).getRetryCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("too many failures: FAILED, and it is not tried again")
    void failedAfterMaxRetries() throws Exception {
        OutboxEvent event = pending();
        doThrow(new RuntimeException("broker down")).when(sender).send(anyString(), anyString());
        LocalDateTime t = LocalDateTime.now();

        for (int i = 0; i < 3; i++) {                                       // max-retries = 3
            poller.drain(t);
            t = t.plusMinutes(10);                                          // always past the backoff
        }

        assertThat(reload(event).getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(reload(event).getRetryCount()).isEqualTo(3);

        reset(sender);
        poller.drain(t.plusHours(1));
        verify(sender, never()).send(anyString(), anyString());
    }

    @Test
    @DisplayName("recovers: a failed attempt followed by a working broker ends as SENT")
    void recoversAfterFailure() throws Exception {
        OutboxEvent event = pending();
        doThrow(new RuntimeException("down")).when(sender).send(anyString(), anyString());
        LocalDateTime t0 = LocalDateTime.now();
        poller.drain(t0);

        doNothing().when(sender).send(anyString(), anyString());
        poller.drain(t0.plusSeconds(30));

        verify(sender, atLeastOnce()).send("spread.events", "{\"k\":\"v\"}");
        assertThat(reload(event).getStatus()).isEqualTo(OutboxStatus.SENT);
    }
}
