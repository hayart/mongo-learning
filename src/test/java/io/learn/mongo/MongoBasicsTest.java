package io.learn.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.learn.mongo.domain.Direction;
import io.learn.mongo.domain.SpreadDetail;
import io.learn.mongo.domain.SpreadHeader;
import io.learn.mongo.domain.SpreadHeaderRepository;
import io.learn.mongo.domain.SpreadStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;

/**
 * START HERE. Each test shows one MongoDB idea. The "raw" checks read the document the way the
 * database stores it (like `db.spread_header.findOne()` in mongosh), not the Java object.
 */
class MongoBasicsTest extends AbstractMongoTest {

    @Autowired
    SpreadHeaderRepository headers;

    private SpreadHeader newHeader() {
        return new SpreadHeader("Retail USD", "RETAIL", "CASH", SpreadStatus.DRAFT, LocalDateTime.now().plusDays(1));
    }

    private Document rawHeader() {
        return mongo.getCollection("spread_header").find().first();
    }

    @Test
    @DisplayName("1. A document is stored in a collection; _id is an ObjectId (a String in Java)")
    void documentAndId() {
        SpreadHeader saved = headers.save(newHeader());

        assertThat(saved.getId()).isNotNull();                       // generated on save
        Document raw = rawHeader();                                   // db.spread_header.findOne()
        assertThat(raw.get("_id")).isInstanceOf(ObjectId.class);
        assertThat(raw.getString("name")).isEqualTo("Retail USD");   // field names = Java field names
        assertThat(raw.getString("_class")).isEqualTo(SpreadHeader.class.getName()); // Spring adds the type
    }

    @Test
    @DisplayName("2. Enums are stored as int codes (custom converter), not as text")
    void enumStoredAsCode() {
        headers.save(newHeader());

        assertThat(rawHeader().get("status")).isEqualTo(1);          // DRAFT = 1
        assertThat(headers.findByStatus(SpreadStatus.DRAFT)).hasSize(1); // and we can still query by enum
    }

    @Test
    @DisplayName("3. BigDecimal is stored as Decimal128 (a real decimal), not as a String")
    void bigDecimalStoredAsDecimal128() {
        mongo.save(new SpreadDetail("h1", "USD/AMD", Direction.BUY, new BigDecimal("0.0150")));

        Document raw = mongo.getCollection("spread_detail").find().first();
        assertThat(raw.get("spreadValue")).isInstanceOf(Decimal128.class);
        assertThat(raw.get("direction")).isEqualTo(1);               // BUY = 1
        SpreadDetail read = mongo.findAll(SpreadDetail.class).getFirst();
        assertThat(read.getSpreadValue()).isEqualByComparingTo("0.0150");
    }

    @Test
    @DisplayName("4. Indexes from annotations are created in the database")
    void indexesAreCreated() {
        var names = mongo.indexOps(SpreadHeader.class).getIndexInfo().stream().map(i -> i.getName()).toList();

        assertThat(names).contains("_id_", "idx_status_segment_product", "effectiveTo");
        // mongosh:  db.spread_header.getIndexes()
    }

    @Test
    @DisplayName("5. @Version: the second of two stale saves is rejected (optimistic locking)")
    void optimisticLocking() {
        SpreadHeader saved = headers.save(newHeader());
        assertThat(saved.getVersion()).isZero();

        SpreadHeader dealerA = headers.findById(saved.getId()).orElseThrow();
        SpreadHeader dealerB = headers.findById(saved.getId()).orElseThrow();

        dealerA.setName("changed by A");
        headers.save(dealerA);                                       // version 0 -> 1

        dealerB.setName("changed by B");                             // B still holds version 0
        assertThatThrownBy(() -> headers.save(dealerB)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(headers.findById(saved.getId()).orElseThrow().getName()).isEqualTo("changed by A");
    }

    @Test
    @DisplayName("6. Auditing fills createdAt and updatedAt")
    void auditing() throws InterruptedException {
        SpreadHeader saved = headers.save(newHeader());
        assertThat(saved.getCreatedAt()).isNotNull();
        LocalDateTime firstUpdate = saved.getUpdatedAt();

        Thread.sleep(20);
        saved.setName("renamed");
        SpreadHeader again = headers.save(saved);

        assertThat(again.getCreatedAt()).isEqualTo(saved.getCreatedAt());   // unchanged
        assertThat(again.getUpdatedAt()).isAfter(firstUpdate);              // moved forward
    }
}
