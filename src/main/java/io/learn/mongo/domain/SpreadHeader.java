package io.learn.mongo.domain;

import java.time.LocalDateTime;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * One "spread matrix" (simplified fx_spread_matrix_header). A document = one JSON-like record.
 * The header says WHO the spreads apply to; the rows live in {@link SpreadDetail}.
 */
@Document(collection = "spread_header")
// Same idea as idx_active_target_lookup: one index that matches the most common lookup, field order matters.
@CompoundIndex(name = "idx_status_segment_product", def = "{'status': 1, 'segment': 1, 'product': 1}")
public class SpreadHeader {

    @Id
    private String id;               // stored as ObjectId in Mongo, a String in Java
    private String name;
    private String segment;
    private String product;
    private SpreadStatus status;
    @Indexed
    private LocalDateTime effectiveTo;

    @Version
    private Long version;            // optimistic locking: a stale save throws OptimisticLockingFailureException

    @CreatedDate
    private LocalDateTime createdAt; // filled by @EnableMongoAuditing
    @LastModifiedDate
    private LocalDateTime updatedAt;

    public SpreadHeader() {
    }

    public SpreadHeader(String name, String segment, String product, SpreadStatus status, LocalDateTime effectiveTo) {
        this.name = name;
        this.segment = segment;
        this.product = product;
        this.status = status;
        this.effectiveTo = effectiveTo;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSegment() { return segment; }
    public void setSegment(String segment) { this.segment = segment; }
    public String getProduct() { return product; }
    public void setProduct(String product) { this.product = product; }
    public SpreadStatus getStatus() { return status; }
    public void setStatus(SpreadStatus status) { this.status = status; }
    public LocalDateTime getEffectiveTo() { return effectiveTo; }
    public void setEffectiveTo(LocalDateTime effectiveTo) { this.effectiveTo = effectiveTo; }
    public Long getVersion() { return version; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
