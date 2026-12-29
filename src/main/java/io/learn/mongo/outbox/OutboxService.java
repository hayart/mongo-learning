package io.learn.mongo.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;

/** Writes an outbox row. Call it INSIDE the same transaction as the business change. */
@Service
public class OutboxService {

    private final OutboxEventRepository repository;
    private final ObjectMapper mapper;

    public OutboxService(OutboxEventRepository repository, ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public OutboxEvent enqueue(String type, String target, Object payload) {
        try {
            return repository.save(new OutboxEvent(type, target, mapper.writeValueAsString(payload), LocalDateTime.now()));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Cannot serialize outbox payload", e);
        }
    }
}
