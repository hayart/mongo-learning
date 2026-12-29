package io.learn.mongo.config;

import io.learn.mongo.domain.Direction;
import io.learn.mongo.domain.SpreadStatus;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.data.mongodb.config.EnableMongoAuditing;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions.BigDecimalRepresentation;

/**
 * Spring Boot already creates the MongoClient and MongoTemplate from spring.data.mongodb.uri.
 * We only add what Boot cannot guess: auditing, enum codes, BigDecimal format, transactions.
 */
@Configuration
@EnableMongoAuditing   // fills @CreatedDate / @LastModifiedDate
public class MongoConfig {

    /** Transactions are NOT auto-configured for Mongo. Needs a replica set. */
    @Bean
    MongoTransactionManager transactionManager(MongoDatabaseFactory factory) {
        return new MongoTransactionManager(factory);
    }

    @Bean
    MongoCustomConversions mongoCustomConversions() {
        return MongoCustomConversions.create(adapter -> {
            adapter.registerConverters(List.of(
                    new SpreadStatusWriter(), new SpreadStatusReader(),
                    new DirectionWriter(), new DirectionReader()));
            // By default Spring Data stores BigDecimal as a String. Decimal128 is the real decimal type.
            adapter.bigDecimal(BigDecimalRepresentation.DECIMAL128);
        });
    }

    @WritingConverter
    static class SpreadStatusWriter implements Converter<SpreadStatus, Integer> {
        public Integer convert(SpreadStatus s) { return s.getCode(); }
    }

    @ReadingConverter
    static class SpreadStatusReader implements Converter<Integer, SpreadStatus> {
        public SpreadStatus convert(Integer c) { return SpreadStatus.fromCode(c); }
    }

    @WritingConverter
    static class DirectionWriter implements Converter<Direction, Integer> {
        public Integer convert(Direction d) { return d.getCode(); }
    }

    @ReadingConverter
    static class DirectionReader implements Converter<Integer, Direction> {
        public Direction convert(Integer c) { return Direction.fromCode(c); }
    }
}
