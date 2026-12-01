package com.seti.flightcontrol.domain.model;

import com.seti.flightcontrol.domain.exception.DomainValidationException;

import java.time.Instant;
import java.util.UUID;

public record TelemetryPacket(
        String packetId,
        UUID probeId,
        long sequenceNumber,
        Instant probeTimestamp,
        SpatialCoordinates coordinates,
        int batteryLevel,
        SensorReading sensorReading,
        OperationalState operationalState
) {
    private static final int MIN_BATTERY = 0;
    private static final int MAX_BATTERY = 100;
    private static final long MIN_SEQUENCE_NUMBER = 1L;

    public TelemetryPacket {
        if (packetId == null || packetId.isBlank()) {
            throw new DomainValidationException("Identificador de idempotência do pacote (packetId) é obrigatório");
        }
        if (probeId == null) {
            throw new DomainValidationException("Identificador da sonda (probeId) é obrigatório");
        }
        if (sequenceNumber < MIN_SEQUENCE_NUMBER) {
            throw new DomainValidationException("Número de sequência da telemetria deve ser maior ou igual a 1");
        }
        if (probeTimestamp == null) {
            throw new DomainValidationException("Timestamp de emissão da sonda é obrigatório");
        }
        if (coordinates == null) {
            throw new DomainValidationException("Coordenadas espaciais são obrigatórias no pacote de telemetria");
        }
        if (batteryLevel < MIN_BATTERY || batteryLevel > MAX_BATTERY) {
            throw new DomainValidationException("Nível de bateria no pacote deve estar entre 0 e 100");
        }
        if (sensorReading == null) {
            throw new DomainValidationException("Leitura dos sensores é obrigatória no pacote de telemetria");
        }
        if (operationalState == null) {
            throw new DomainValidationException("Estado operacional reportado é obrigatório");
        }
    }
}
