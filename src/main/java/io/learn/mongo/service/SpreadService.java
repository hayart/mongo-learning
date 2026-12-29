package io.learn.mongo.service;

import io.learn.mongo.domain.SpreadDetail;
import io.learn.mongo.domain.SpreadDetailRepository;
import io.learn.mongo.domain.SpreadHeader;
import io.learn.mongo.domain.SpreadHeaderRepository;
import io.learn.mongo.domain.SpreadStatus;
import io.learn.mongo.outbox.OutboxService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SpreadService {

    public static final String QUEUE = "spread.events";

    private final SpreadHeaderRepository headers;
    private final SpreadDetailRepository details;
    private final OutboxService outbox;

    public SpreadService(SpreadHeaderRepository headers, SpreadDetailRepository details, OutboxService outbox) {
        this.headers = headers;
        this.details = details;
        this.outbox = outbox;
    }

    /** Saves a DRAFT header and its rows. Two collections, one transaction: all or nothing. */
    @Transactional
    public SpreadHeader createDraft(SpreadHeader header, List<SpreadDetail> rows) {
        header.setStatus(SpreadStatus.DRAFT);
        SpreadHeader saved = headers.save(header);
        rows.forEach(r -> r.setHeaderId(saved.getId()));
        details.saveAll(rows);
        return saved;
    }

    /**
     * DRAFT -> ACTIVE and tell the world about it. The header update and the outbox rows are written in ONE
     * transaction, so there is never an ACTIVE header without its events (or events without the header).
     * fx-settings does the same two writes WITHOUT a transaction around them.
     */
    @Transactional
    public SpreadHeader activate(String headerId) {
        SpreadHeader header = headers.findById(headerId)
                .orElseThrow(() -> new NoSuchElementException("No header " + headerId));
        if (header.getStatus() != SpreadStatus.DRAFT) {
            throw new IllegalStateException("Only a DRAFT can be activated, but it is " + header.getStatus());
        }
        header.setStatus(SpreadStatus.ACTIVE);
        SpreadHeader saved = headers.save(header);

        outbox.enqueue("HEADER_ACTIVATED", QUEUE, Map.of("headerId", saved.getId(), "name", saved.getName()));
        for (SpreadDetail d : details.findByHeaderId(saved.getId())) {
            outbox.enqueue("DETAIL_ACTIVATED", QUEUE, Map.of(
                    "headerId", saved.getId(), "currencyPair", d.getCurrencyPair(),
                    "direction", d.getDirection().name(), "spread", d.getSpreadValue()));
        }
        return saved;
    }

    /** Called by the scheduled job: ACTIVE headers whose effectiveTo has passed become CLOSED. */
    @Transactional
    public int closeExpired(LocalDateTime now) {
        List<SpreadHeader> expired = headers.findByStatusAndEffectiveToBefore(SpreadStatus.ACTIVE, now);
        for (SpreadHeader h : expired) {
            h.setStatus(SpreadStatus.CLOSED);
            headers.save(h);
            outbox.enqueue("HEADER_CLOSED", QUEUE, Map.of("headerId", h.getId()));
        }
        return expired.size();
    }
}
