package io.learn.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;

import io.learn.mongo.domain.Direction;
import io.learn.mongo.domain.SpreadDetail;
import io.learn.mongo.domain.SpreadDetailRepository;
import io.learn.mongo.domain.SpreadHeader;
import io.learn.mongo.domain.SpreadHeaderRepository;
import io.learn.mongo.domain.SpreadStatus;
import io.learn.mongo.outbox.OutboxEvent;
import io.learn.mongo.outbox.OutboxEventRepository;
import io.learn.mongo.outbox.OutboxService;
import io.learn.mongo.outbox.OutboxStatus;
import io.learn.mongo.service.SpreadService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** The outbox pattern + MongoDB transactions: the header change and its events are saved together or not at all. */
class ActivationTransactionTest extends AbstractMongoTest {

    @Autowired
    SpreadService service;
    @Autowired
    SpreadHeaderRepository headers;
    @Autowired
    SpreadDetailRepository details;
    @Autowired
    OutboxEventRepository outbox;
    @MockitoSpyBean
    OutboxService outboxService;     // a real bean that we can make fail on demand

    private SpreadHeader draftWithTwoRows() {
        return service.createDraft(
                new SpreadHeader("Retail", "RETAIL", "CASH", null, LocalDateTime.now().plusDays(1)),
                List.of(new SpreadDetail(null, "USD/AMD", Direction.BUY, new BigDecimal("1.5")),
                        new SpreadDetail(null, "EUR/AMD", Direction.SELL, new BigDecimal("2.0"))));
    }

    @Test
    @DisplayName("createDraft saves the header and its rows (two collections)")
    void createDraft() {
        SpreadHeader draft = draftWithTwoRows();

        assertThat(draft.getStatus()).isEqualTo(SpreadStatus.DRAFT);
        assertThat(details.countByHeaderId(draft.getId())).isEqualTo(2);
    }

    @Test
    @DisplayName("activate: header becomes ACTIVE and one PENDING event per header + row is written")
    void activateWritesOutbox() {
        SpreadHeader draft = draftWithTwoRows();

        service.activate(draft.getId());

        assertThat(headers.findById(draft.getId()).orElseThrow().getStatus()).isEqualTo(SpreadStatus.ACTIVE);
        List<OutboxEvent> events = outbox.findAll();
        assertThat(events).hasSize(3);                                // 1 header + 2 rows
        assertThat(events).allMatch(e -> e.getStatus() == OutboxStatus.PENDING);
        assertThat(events).extracting(OutboxEvent::getType)
                .containsExactlyInAnyOrder("HEADER_ACTIVATED", "DETAIL_ACTIVATED", "DETAIL_ACTIVATED");
    }

    @Test
    @DisplayName("if writing an event fails, the header update is rolled back too")
    void failureRollsEverythingBack() {
        SpreadHeader draft = draftWithTwoRows();
        doCallRealMethod().doThrow(new IllegalStateException("outbox down"))   // 1st event ok, 2nd fails
                .when(outboxService).enqueue(anyString(), anyString(), any());

        assertThatThrownBy(() -> service.activate(draft.getId())).hasMessage("outbox down");

        assertThat(headers.findById(draft.getId()).orElseThrow().getStatus())
                .as("header must still be DRAFT").isEqualTo(SpreadStatus.DRAFT);
        assertThat(outbox.count()).as("the first event must be rolled back too").isZero();
    }

    @Test
    @DisplayName("a header that is not a DRAFT cannot be activated")
    void cannotActivateTwice() {
        SpreadHeader draft = draftWithTwoRows();
        service.activate(draft.getId());

        assertThatThrownBy(() -> service.activate(draft.getId()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ACTIVE");
    }
}
