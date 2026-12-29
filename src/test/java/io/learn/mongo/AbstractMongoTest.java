package io.learn.mongo;

import io.learn.mongo.domain.SpreadDetail;
import io.learn.mongo.domain.SpreadHeader;
import io.learn.mongo.outbox.OutboxEvent;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;

/**
 * Base for all tests: ONE real MongoDB (a single-node replica set, so transactions work) shared by every
 * test class. Testcontainers starts it in Docker and removes it when the tests end.
 * Scheduling is off so background jobs cannot change the data under a test.
 */
@SpringBootTest(properties = {"demo.scheduling.enabled=false", "demo.outbox.max-retries=3"})
abstract class AbstractMongoTest {

    static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7");

    static {
        MONGO.start();
    }

    @DynamicPropertySource
    static void mongoProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.uri", () -> MONGO.getReplicaSetUrl("learn"));
    }

    @Autowired
    protected MongoTemplate mongo;

    /** Empty the collections, but keep them (and their indexes). */
    @BeforeEach
    void cleanData() {
        mongo.remove(new Query(), SpreadHeader.class);
        mongo.remove(new Query(), SpreadDetail.class);
        mongo.remove(new Query(), OutboxEvent.class);
    }
}
