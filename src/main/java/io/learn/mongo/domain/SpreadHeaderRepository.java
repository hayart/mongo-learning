package io.learn.mongo.domain;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Spring writes the queries from the method names ("derived queries"), as in fx-settings. */
public interface SpreadHeaderRepository extends MongoRepository<SpreadHeader, String> {

    List<SpreadHeader> findByStatus(SpreadStatus status);

    List<SpreadHeader> findByStatusAndSegmentAndProduct(SpreadStatus status, String segment, String product);

    List<SpreadHeader> findByStatusAndEffectiveToBefore(SpreadStatus status, LocalDateTime time);

    boolean existsBySegmentAndStatus(String segment, SpreadStatus status);
}
