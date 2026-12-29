package io.learn.mongo.domain;

/** Stored in Mongo as an int code (see MongoConfig converters), like SpreadMatrixStatus in fx-settings. */
public enum SpreadStatus {
    DRAFT(1), ACTIVE(2), CLOSED(3);

    private final int code;

    SpreadStatus(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static SpreadStatus fromCode(int code) {
        for (SpreadStatus s : values()) {
            if (s.code == code) {
                return s;
            }
        }
        throw new IllegalArgumentException("Unknown SpreadStatus code " + code);
    }
}
