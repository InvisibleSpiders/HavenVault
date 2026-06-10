package dev.invisiblespiders.havenvault.api.model;

import java.util.Objects;
import java.util.Optional;

public final class VaultResult<T> {
    private final T value;
    private final VaultFailure failure;
    private final String message;

    private VaultResult(T value, VaultFailure failure, String message) {
        this.value = value;
        this.failure = failure;
        this.message = message == null ? "" : message;
    }

    public static <T> VaultResult<T> success(T value) {
        return new VaultResult<>(Objects.requireNonNull(value, "value"), null, "");
    }

    public static VaultResult<Void> success() {
        return new VaultResult<>(null, null, "");
    }

    public static <T> VaultResult<T> failure(VaultFailure failure, String message) {
        return new VaultResult<>(null, Objects.requireNonNull(failure, "failure"), message);
    }

    public boolean succeeded() {
        return failure == null;
    }

    public Optional<T> value() {
        return Optional.ofNullable(value);
    }

    public Optional<VaultFailure> failure() {
        return Optional.ofNullable(failure);
    }

    public String message() {
        return message;
    }
}
