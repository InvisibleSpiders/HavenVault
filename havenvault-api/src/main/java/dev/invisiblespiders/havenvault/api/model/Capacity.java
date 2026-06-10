package dev.invisiblespiders.havenvault.api.model;

import java.util.Objects;
import java.util.OptionalLong;

public record Capacity(OptionalLong limit) {
    public Capacity {
        Objects.requireNonNull(limit, "limit");
        if (limit.isPresent() && limit.getAsLong() < 0) {
            throw new IllegalArgumentException("limit must be non-negative");
        }
    }

    public static Capacity unlimited() {
        return new Capacity(OptionalLong.empty());
    }

    public static Capacity limited(long limit) {
        return new Capacity(OptionalLong.of(limit));
    }

    public boolean isUnlimited() {
        return limit.isEmpty();
    }
}
