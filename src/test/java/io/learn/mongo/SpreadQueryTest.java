package io.learn.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import io.learn.mongo.domain.SpreadHeader;
import io.learn.mongo.domain.SpreadHeaderRepository;
import io.learn.mongo.domain.SpreadStatus;
import io.learn.mongo.service.SpreadSearchService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Two ways to query: derived methods (names become queries) and MongoTemplate + Query (dynamic filters). */
class SpreadQueryTest extends AbstractMongoTest {

    @Autowired
    SpreadHeaderRepository headers;
    @Autowired
    SpreadSearchService search;

    @BeforeEach
    void data() {
        LocalDateTime now = LocalDateTime.now();
        headers.save(new SpreadHeader("A", "RETAIL", "CASH", SpreadStatus.ACTIVE, now.plusDays(1)));
        headers.save(new SpreadHeader("B", "RETAIL", "NON-CASH", SpreadStatus.ACTIVE, now.minusDays(1)));
        headers.save(new SpreadHeader("C", "VIP", "CASH", SpreadStatus.ACTIVE, now.plusDays(1)));
        headers.save(new SpreadHeader("D", "RETAIL", "CASH", SpreadStatus.DRAFT, now.plusDays(1)));
    }

    @Test
    @DisplayName("derived queries: the method name is the query")
    void derivedQueries() {
        // db.spread_header.find({status: 2, segment: "RETAIL", product: "CASH"})
        assertThat(headers.findByStatusAndSegmentAndProduct(SpreadStatus.ACTIVE, "RETAIL", "CASH"))
                .extracting(SpreadHeader::getName).containsExactly("A");

        // db.spread_header.find({status: 2, effectiveTo: {$lt: now}})
        assertThat(headers.findByStatusAndEffectiveToBefore(SpreadStatus.ACTIVE, LocalDateTime.now()))
                .extracting(SpreadHeader::getName).containsExactly("B");

        assertThat(headers.existsBySegmentAndStatus("VIP", SpreadStatus.ACTIVE)).isTrue();
        assertThat(headers.existsBySegmentAndStatus("VIP", SpreadStatus.DRAFT)).isFalse();
    }

    @Test
    @DisplayName("dynamic query: only the filters that are given are applied")
    void dynamicFilters() {
        assertThat(search.search(null, null, null, 0, 10).getTotalElements()).isEqualTo(4);
        assertThat(search.search(SpreadStatus.ACTIVE, null, null, 0, 10).getTotalElements()).isEqualTo(3);
        assertThat(search.search(SpreadStatus.ACTIVE, "RETAIL", null, 0, 10).getTotalElements()).isEqualTo(2);
        assertThat(search.search(null, null, "non-cash", 0, 10).getContent())      // case-insensitive
                .extracting(SpreadHeader::getName).containsExactly("B");
    }

    @Test
    @DisplayName("paging: page size, total count, newest first")
    void paging() {
        var firstPage = search.search(null, null, null, 0, 3);
        var secondPage = search.search(null, null, null, 1, 3);

        assertThat(firstPage.getContent()).hasSize(3);
        assertThat(secondPage.getContent()).hasSize(1);
        assertThat(firstPage.getTotalElements()).isEqualTo(4);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(firstPage.getContent().getFirst().getName()).isEqualTo("D");   // saved last = newest
    }
}
