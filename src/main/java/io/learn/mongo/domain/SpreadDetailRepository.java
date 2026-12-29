package io.learn.mongo.domain;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SpreadDetailRepository extends MongoRepository<SpreadDetail, String> {

    List<SpreadDetail> findByHeaderId(String headerId);

    long countByHeaderId(String headerId);

    void deleteByHeaderId(String headerId);
}
