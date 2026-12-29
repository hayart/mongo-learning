package io.learn.mongo.domain;

import java.math.BigDecimal;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

/** One row of a matrix (simplified fx_spread_matrix_detail). Points to its header by id, like a foreign key. */
@Document(collection = "spread_detail")
@CompoundIndex(name = "idx_header_pair_direction", def = "{'headerId': 1, 'currencyPair': 1, 'direction': 1}")
public class SpreadDetail {

    @Id
    private String id;
    private String headerId;
    private String currencyPair;     // e.g. "USD/AMD"
    private Direction direction;
    private BigDecimal spreadValue;  // stored as Decimal128 (see MongoConfig), not as a String

    public SpreadDetail() {
    }

    public SpreadDetail(String headerId, String currencyPair, Direction direction, BigDecimal spreadValue) {
        this.headerId = headerId;
        this.currencyPair = currencyPair;
        this.direction = direction;
        this.spreadValue = spreadValue;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getHeaderId() { return headerId; }
    public void setHeaderId(String headerId) { this.headerId = headerId; }
    public String getCurrencyPair() { return currencyPair; }
    public void setCurrencyPair(String currencyPair) { this.currencyPair = currencyPair; }
    public Direction getDirection() { return direction; }
    public void setDirection(Direction direction) { this.direction = direction; }
    public BigDecimal getSpreadValue() { return spreadValue; }
    public void setSpreadValue(BigDecimal spreadValue) { this.spreadValue = spreadValue; }
}
