package com.seti.flightcontrol.domain.model;

import com.seti.flightcontrol.domain.exception.DomainValidationException;

import java.time.Instant;
import java.util.UUID;

public record CommunicationLogEntry(
        UUID id,
        UUID probeId,
        String messageId,
        CommunicationDirection direction,
        long sequenceNumber,
        String summary,
        boolean outOfOrder,
        boolean duplicate,
        Instant probeTimestamp,
        Instant earthReceivedAt
) {
    public CommunicationLogEntry {
        if (id == null) {
            throw new DomainValidationException("Identificador do registro de comunicação é obrigatório");
        }
        if (probeId == null) {
            throw new DomainValidationException("Identificador da sonda é obrigatório no histórico");
        }
        if (messageId == null || messageId.isBlank()) {
            throw new DomainValidationException("Identificador da mensagem (messageId) é obrigatório");
        }
        if (direction == null) {
            throw new DomainValidationException("Direção da comunicação é obrigatória");
        }
        if (summary == null || summary.isBlank()) {
            throw new DomainValidationException("Resumo da comunicação é obrigatório");
        }
        if (probeTimestamp == null || earthReceivedAt == null) {
            throw new DomainValidationException("Timestamps de emissão e recebimento são obrigatórios");
        }
    }
}
