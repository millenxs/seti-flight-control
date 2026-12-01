package com.seti.flightcontrol.domain.model;

import com.seti.flightcontrol.domain.exception.DomainValidationException;
import com.seti.flightcontrol.domain.exception.InvalidProbeStateTransitionException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public class Probe {

    public static final int MIN_BATTERY_LEVEL = 0;
    public static final int MAX_BATTERY_LEVEL = 100;
    public static final int LOW_POWER_THRESHOLD = 20;
    public static final int CRITICAL_SAFE_MODE_THRESHOLD = 5;
    public static final int SOLAR_RECHARGE_BOOST = 35;
    public static final int MAX_TRACKED_PACKET_IDS = 1000;

    private final UUID id;
    private final String callSign;
    private final String missionName;
    private SpatialCoordinates coordinates;
    private int batteryLevel;
    private SensorReading sensorReading;
    private OperationalState operationalState;
    private long lastTelemetrySequence;
    private Instant lastCommunicationAt;
    private final List<ProbeCommand> commandQueue;
    private final List<CommunicationLogEntry> communicationHistory;
    private final Set<String> processedPacketIds;

    public Probe(
            UUID id,
            String callSign,
            String missionName,
            SpatialCoordinates coordinates,
            int batteryLevel,
            SensorReading sensorReading,
            OperationalState operationalState,
            long lastTelemetrySequence,
            Instant lastCommunicationAt
    ) {
        validateRegistrationInvariants(id, callSign, missionName, coordinates, batteryLevel, sensorReading, operationalState, lastCommunicationAt);
        this.id = id;
        this.callSign = callSign.trim().toUpperCase();
        this.missionName = missionName.trim();
        this.coordinates = coordinates;
        this.batteryLevel = batteryLevel;
        this.sensorReading = sensorReading;
        this.operationalState = evaluateAutomaticBatteryState(operationalState, batteryLevel);
        this.lastTelemetrySequence = Math.max(0L, lastTelemetrySequence);
        this.lastCommunicationAt = lastCommunicationAt;
        this.commandQueue = new ArrayList<>();
        this.communicationHistory = new ArrayList<>();
        this.processedPacketIds = new LinkedHashSet<>();
    }

    public static Probe registerNew(
            UUID id,
            String callSign,
            String missionName,
            SpatialCoordinates initialCoordinates,
            int initialBatteryLevel,
            SensorReading initialSensors,
            Instant registeredAt
    ) {
        return new Probe(
                id,
                callSign,
                missionName,
                initialCoordinates,
                initialBatteryLevel,
                initialSensors,
                OperationalState.NOMINAL,
                0L,
                registeredAt
        );
    }

    private static void validateRegistrationInvariants(
            UUID id,
            String callSign,
            String missionName,
            SpatialCoordinates coordinates,
            int batteryLevel,
            SensorReading sensorReading,
            OperationalState operationalState,
            Instant lastCommunicationAt
    ) {
        if (id == null) {
            throw new DomainValidationException("Identificador único da sonda é obrigatório");
        }
        if (callSign == null || callSign.isBlank()) {
            throw new DomainValidationException("CallSign (código de chamada) da sonda é obrigatório");
        }
        if (missionName == null || missionName.isBlank()) {
            throw new DomainValidationException("Nome da missão é obrigatório");
        }
        if (coordinates == null) {
            throw new DomainValidationException("Coordenadas iniciais da sonda são obrigatórias");
        }
        if (batteryLevel < MIN_BATTERY_LEVEL || batteryLevel > MAX_BATTERY_LEVEL) {
            throw new DomainValidationException("Nível de bateria da sonda deve estar entre 0 e 100");
        }
        if (sensorReading == null) {
            throw new DomainValidationException("Leitura inicial dos sensores é obrigatória");
        }
        if (operationalState == null) {
            throw new DomainValidationException("Estado operacional inicial é obrigatório");
        }
        if (lastCommunicationAt == null) {
            throw new DomainValidationException("Timestamp da última comunicação é obrigatório");
        }
    }

    public boolean enqueueCommand(ProbeCommand command, Instant receivedAt) {
        if (command == null || receivedAt == null) {
            throw new DomainValidationException("Comando e timestamp de recebimento são obrigatórios");
        }
        if (!this.id.equals(command.getProbeId())) {
            throw new DomainValidationException("Comando pertence a outra sonda espacial");
        }
        if (isDuplicateCommand(command)) {
            appendLog(command.getIdempotencyKey(), CommunicationDirection.EARTH_TO_PROBE,
                    this.lastTelemetrySequence, "Comando duplicado descartado: " + command.getType(),
                    false, true, command.getCreatedAt(), receivedAt);
            return false;
        }
        this.commandQueue.add(command);
        appendLog(command.getIdempotencyKey(), CommunicationDirection.EARTH_TO_PROBE,
                this.lastTelemetrySequence, "Comando enfileirado: " + command.getType(),
                false, false, command.getCreatedAt(), receivedAt);
        return true;
    }

    public Optional<ProbeCommand> executeNextQueuedCommand(Instant executedAt) {
        if (executedAt == null) {
            throw new DomainValidationException("Timestamp de execução do comando é obrigatório");
        }
        if (this.operationalState == OperationalState.OFFLINE) {
            return Optional.empty();
        }
        Optional<ProbeCommand> nextCandidate = findNextExecutableCandidate();
        if (nextCandidate.isEmpty()) {
            return Optional.empty();
        }
        ProbeCommand command = nextCandidate.get();
        applyCommandSideEffects(command, executedAt);
        return Optional.of(command);
    }

    public TelemetryApplyOutcome applyTelemetry(TelemetryPacket packet, Instant earthReceivedAt) {
        validateTelemetryTarget(packet, earthReceivedAt);
        if (this.processedPacketIds.contains(packet.packetId())) {
            appendLog(packet.packetId(), CommunicationDirection.PROBE_TO_EARTH,
                    packet.sequenceNumber(), "Pacote de telemetria duplicado descartado",
                    false, true, packet.probeTimestamp(), earthReceivedAt);
            return TelemetryApplyOutcome.IGNORED_DUPLICATE;
        }

        trackProcessedPacketId(packet.packetId());

        if (packet.sequenceNumber() <= this.lastTelemetrySequence) {
            appendLog(packet.packetId(), CommunicationDirection.PROBE_TO_EARTH,
                    packet.sequenceNumber(),
                    "Telemetria fora de ordem registrada apenas no histórico (seq=%d, atual=%d)"
                            .formatted(packet.sequenceNumber(), this.lastTelemetrySequence),
                    true, false, packet.probeTimestamp(), earthReceivedAt);
            return TelemetryApplyOutcome.RECORDED_OUT_OF_ORDER_STALE;
        }

        updateLiveOperationalSnapshot(packet, earthReceivedAt);
        appendLog(packet.packetId(), CommunicationDirection.PROBE_TO_EARTH,
                packet.sequenceNumber(),
                "Telemetria aplicada em ordem (seq=%d, bateria=%d%%)".formatted(packet.sequenceNumber(), this.batteryLevel),
                false, false, packet.probeTimestamp(), earthReceivedAt);
        return TelemetryApplyOutcome.APPLIED_IN_ORDER;
    }

    public void markOffline(Instant detectedAt, String reason) {
        if (detectedAt == null) {
            throw new DomainValidationException("Timestamp de perda de sinal é obrigatório");
        }
        this.operationalState = OperationalState.OFFLINE;
        String detail = (reason == null || reason.isBlank()) ? "Perda de janela de comunicação" : reason.trim();
        appendLog("SIGNAL-LOSS-" + detectedAt.toEpochMilli(), CommunicationDirection.PROBE_TO_EARTH,
                this.lastTelemetrySequence, "Sonda OFFLINE: " + detail,
                false, false, detectedAt, detectedAt);
    }

    public void restoreSignal(Instant reconnectedAt) {
        if (reconnectedAt == null) {
            throw new DomainValidationException("Timestamp de reconexão é obrigatório");
        }
        this.operationalState = evaluateAutomaticBatteryState(OperationalState.NOMINAL, this.batteryLevel);
        this.lastCommunicationAt = reconnectedAt;
        appendLog("SIGNAL-RESTORED-" + reconnectedAt.toEpochMilli(), CommunicationDirection.PROBE_TO_EARTH,
                this.lastTelemetrySequence, "Sinal restabelecido. Estado atual: " + this.operationalState,
                false, false, reconnectedAt, reconnectedAt);
    }

    private boolean isDuplicateCommand(ProbeCommand candidate) {
        return this.commandQueue.stream()
                .anyMatch(existing -> existing.getId().equals(candidate.getId())
                        || existing.getIdempotencyKey().equalsIgnoreCase(candidate.getIdempotencyKey()));
    }

    private Optional<ProbeCommand> findNextExecutableCandidate() {
        return this.commandQueue.stream()
                .filter(ProbeCommand::isPendingExecution)
                .filter(this::canExecuteUnderCurrentStateAndBattery)
                .findFirst();
    }

    private boolean canExecuteUnderCurrentStateAndBattery(ProbeCommand command) {
        if (command.getType() == CommandType.RECHARGE_SOLAR_ARRAYS
                || command.getType() == CommandType.ENTER_SAFE_MODE) {
            return true;
        }
        if (command.getType() == CommandType.RESUME_NOMINAL) {
            return this.batteryLevel > CRITICAL_SAFE_MODE_THRESHOLD;
        }
        if (!this.operationalState.canExecuteCommandsImmediately()) {
            return false;
        }
        return this.batteryLevel >= command.getType().getEstimatedBatteryCost();
    }

    private void applyCommandSideEffects(ProbeCommand command, Instant executedAt) {
        if (command.getType() == CommandType.RECHARGE_SOLAR_ARRAYS) {
            this.batteryLevel = Math.min(MAX_BATTERY_LEVEL, this.batteryLevel + SOLAR_RECHARGE_BOOST);
            this.operationalState = evaluateAutomaticBatteryState(OperationalState.NOMINAL, this.batteryLevel);
        } else if (command.getType() == CommandType.ENTER_SAFE_MODE) {
            this.operationalState = OperationalState.SAFE_MODE;
        } else if (command.getType() == CommandType.RESUME_NOMINAL) {
            if (this.batteryLevel <= CRITICAL_SAFE_MODE_THRESHOLD) {
                throw new InvalidProbeStateTransitionException(
                        this.operationalState, OperationalState.NOMINAL, "Bateria em nível crítico");
            }
            this.operationalState = evaluateAutomaticBatteryState(OperationalState.NOMINAL, this.batteryLevel);
        } else {
            this.batteryLevel = Math.max(MIN_BATTERY_LEVEL,
                    this.batteryLevel - command.getType().getEstimatedBatteryCost());
            this.operationalState = evaluateAutomaticBatteryState(OperationalState.EXECUTING_COMMAND, this.batteryLevel);
        }

        command.markExecuted(executedAt);
        this.lastCommunicationAt = executedAt;
        appendLog(command.getIdempotencyKey(), CommunicationDirection.PROBE_TO_EARTH,
                this.lastTelemetrySequence, "Comando executado pela sonda: " + command.getType(),
                false, false, executedAt, executedAt);
    }

    private void validateTelemetryTarget(TelemetryPacket packet, Instant earthReceivedAt) {
        if (packet == null || earthReceivedAt == null) {
            throw new DomainValidationException("Pacote de telemetria e timestamp de recebimento são obrigatórios");
        }
        if (!this.id.equals(packet.probeId())) {
            throw new DomainValidationException("Pacote de telemetria pertence a outra sonda");
        }
    }

    private void trackProcessedPacketId(String packetId) {
        if (this.processedPacketIds.size() >= MAX_TRACKED_PACKET_IDS) {
            String oldestPacketId = this.processedPacketIds.iterator().next();
            this.processedPacketIds.remove(oldestPacketId);
        }
        this.processedPacketIds.add(packetId);
    }

    private void updateLiveOperationalSnapshot(TelemetryPacket packet, Instant earthReceivedAt) {
        this.coordinates = packet.coordinates();
        this.batteryLevel = packet.batteryLevel();
        this.sensorReading = packet.sensorReading();
        this.operationalState = evaluateAutomaticBatteryState(packet.operationalState(), packet.batteryLevel());
        this.lastTelemetrySequence = packet.sequenceNumber();
        this.lastCommunicationAt = earthReceivedAt;
    }

    private static OperationalState evaluateAutomaticBatteryState(
            OperationalState requestedState,
            int currentBattery
    ) {
        if (requestedState == OperationalState.OFFLINE) {
            return OperationalState.OFFLINE;
        }
        if (currentBattery <= CRITICAL_SAFE_MODE_THRESHOLD) {
            return OperationalState.SAFE_MODE;
        }
        if (requestedState == OperationalState.SAFE_MODE) {
            return OperationalState.SAFE_MODE;
        }
        if (currentBattery <= LOW_POWER_THRESHOLD) {
            return OperationalState.LOW_POWER;
        }
        return requestedState;
    }

    private void appendLog(
            String messageId,
            CommunicationDirection direction,
            long sequenceNumber,
            String summary,
            boolean outOfOrder,
            boolean duplicate,
            Instant probeTimestamp,
            Instant earthReceivedAt
    ) {
        this.communicationHistory.add(new CommunicationLogEntry(
                UUID.randomUUID(),
                this.id,
                messageId,
                direction,
                sequenceNumber,
                summary,
                outOfOrder,
                duplicate,
                probeTimestamp,
                earthReceivedAt
        ));
    }

    public UUID getId() {
        return id;
    }

    public String getCallSign() {
        return callSign;
    }

    public String getMissionName() {
        return missionName;
    }

    public SpatialCoordinates getCoordinates() {
        return coordinates;
    }

    public int getBatteryLevel() {
        return batteryLevel;
    }

    public SensorReading getSensorReading() {
        return sensorReading;
    }

    public OperationalState getOperationalState() {
        return operationalState;
    }

    public long getLastTelemetrySequence() {
        return lastTelemetrySequence;
    }

    public Instant getLastCommunicationAt() {
        return lastCommunicationAt;
    }

    public List<ProbeCommand> getCommandQueue() {
        return List.copyOf(commandQueue);
    }

    public List<CommunicationLogEntry> getCommunicationHistory() {
        return List.copyOf(communicationHistory);
    }
}
