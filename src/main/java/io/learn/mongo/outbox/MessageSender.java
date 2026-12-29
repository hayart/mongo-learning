package io.learn.mongo.outbox;

/** Where outbox messages finally go. fx-settings uses RabbitTemplate here; we only log, to stay simple. */
public interface MessageSender {
    void send(String target, String payload) throws Exception;
}
