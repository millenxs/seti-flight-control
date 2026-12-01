package com.seti.flightcontrol.domain.model;

import com.seti.flightcontrol.domain.exception.DomainValidationException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public class ProbeCommand {

    public static final int DEFAULT_MAX_ATTEMPTS = 3;

    private final UUID id;
    private final String idempotencyKey;
    private final UUID probeId;
    private final CommandType type;
    private final String payload;
    private final int maxAttempts;
    private final Instant createdAt;
    private CommandStatus status;
    private int attemptCount;
    private Instant updatedAt;

    public ProbeCommand(
            UUID id,
            String idempotencyKey,
            UUID probeId,
            CommandType type,
            String payload,
            CommandStatus status,
            int attemptCount,
            int maxAttempts,
            Instant createdAt,
            Instant updatedAt
    ) {
        validateInvariants(id, idempotencyKey, probeId, type, status, attemptCount, maxAttempts, createdAt, updatedAt);
        this.id = id;
        this.idempotencyKey = idempotencyKey.trim();
        this.probeId = probeId;
        this.type = type;
        this.payload = payload == null ? "" : payload.trim();
        this.status = status;
        this.attemptCount = attemptCount;
        this.maxAttempts = maxAttempts;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static ProbeCommand createNew(
            String idempotencyKey,
            UUID probeId,
            CommandType type,
            String payload,
            Instant now
    ) {
        return new ProbeCommand(
                UUID.randomUUID(),
                idempotencyKey,
                probeId,
                type,
                payload,
                CommandStatus.QUEUED,
                0,
                DEFAULT_MAX_ATTEMPTS,
                now,
                now
        );
    }

    private static void validateInvariants(
            UUID id,
            String idempotencyKey,
            UUID probeId,
            CommandType type,
            CommandStatus status,
            int attemptCount,
            int maxAttempts,
            Instant createdAt,
            Instant updatedAt
    ) {
        if (id == null) {
            throw new DomainValidationException("Identificador do comando é obrigatório");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new DomainValidationException("Chave de idempotência do comando é obrigatória");
        }
        if (probeId == null) {
            throw new DomainValidationException("Identificador da sonda de destino é obrigatório");
        }
        if (type == null) {
            throw new DomainValidationException("Tipo do comando é obrigatório");
        }
        if (status == null) {
            throw new DomainValidationException("Status do comando é obrigatório");
        }
        if (attemptCount < 0) {
            throw new DomainValidationException("Contador de tentativas não pode ser negativo");
        }
        if (maxAttempts < 1) {
            throw new DomainValidationException("Número máximo de tentativas deve ser pelo menos 1");
        }
        if (createdAt == null || updatedAt == null) {
            throw new DomainValidationException("Timestamps de criação e atualização do comando são obrigatórios");
        }
    }

    public void markDispatched(Instant now) {
        requireTimestamp(now);
        this.attemptCount++;
        this.status = CommandStatus.DISPATCHED;
        this.updatedAt = now;
    }

    public void markAcknowledged(Instant now) {
        requireTimestamp(now);
        this.status = CommandStatus.ACKNOWLEDGED;
        this.updatedAt = now;
    }

    public void markExecuted(Instant now) {
        requireTimestamp(now);
        this.status = CommandStatus.EXECUTED;
        this.updatedAt = now;
    }

    public CommandStatus registerDeliveryFailure(Instant now) {
        requireTimestamp(now);
        this.attemptCount++;
        this.status = (this.attemptCount >= this.maxAttempts)
                ? CommandStatus.DEAD_LETTER
                : CommandStatus.FAILED_RETRYING;
        this.updatedAt = now;
        return this.status;
    }

    public boolean isPendingExecution() {
        return this.status == CommandStatus.QUEUED
                || this.status == CommandStatus.DISPATCHED
                || this.status == CommandStatus.ACKNOWLEDGED
                || this.status == CommandStatus.FAILED_RETRYING;
    }

    private static void requireTimestamp(Instant now) {
        if (now == null) {
            throw new DomainValidationException("Timestamp da transição do comando é obrigatório");
        }
    }

    public UUID getId() {
        return id;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public UUID getProbeId() {
        return probeId;
    }

    public CommandType getType() {
        return type;
    }

    public String getPayload() {
        return payload;
    }

    public CommandStatus getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ProbeCommand that)) return false;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
