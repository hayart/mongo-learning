package io.learn.mongo.domain;

public enum Direction {
    BUY(1), SELL(2);

    private final int code;

    Direction(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static Direction fromCode(int code) {
        for (Direction d : values()) {
            if (d.code == code) {
                return d;
            }
        }
        throw new IllegalArgumentException("Unknown Direction code " + code);
    }
}
