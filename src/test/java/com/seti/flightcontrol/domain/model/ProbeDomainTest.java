package com.seti.flightcontrol.domain.model;

import com.seti.flightcontrol.domain.exception.DomainValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProbeDomainTest {

    private UUID probeId;
    private Instant baseTime;
    private SpatialCoordinates initialCoordinates;
    private SensorReading initialSensors;
    private Probe probe;

    @BeforeEach
    void setUp() {
        probeId = UUID.randomUUID();
        baseTime = Instant.parse("2026-12-01T12:00:00Z");
        initialCoordinates = new SpatialCoordinates(18.4447, 77.4508, 0.0, 0.12, CelestialZone.MARS_SURFACE);
        initialSensors = new SensorReading(-62.5, 0.24, -95.0, false);
        probe = Probe.registerNew(
                probeId,
                "ares-perseverance-01",
                "Mars Jezero Crater Exploration",
                initialCoordinates,
                85,
                initialSensors,
                baseTime
        );
    }

    @Test
    @DisplayName("Deve registrar sonda com callSign normalizado em maiúsculas e estado NOMINAL")
    void shouldRegisterProbeWithNormalizedCallSignAndNominalState() {
        assertEquals("ARES-PERSEVERANCE-01", probe.getCallSign());
        assertEquals(OperationalState.NOMINAL, probe.getOperationalState());
        assertEquals(85, probe.getBatteryLevel());
        assertEquals(0L, probe.getLastTelemetrySequence());
    }

    @Test
    @DisplayName("Deve descartar comando duplicado com a mesma chave de idempotência")
    void shouldRejectDuplicateCommandWithSameIdempotencyKey() {
        ProbeCommand firstCommand = ProbeCommand.createNew(
                "cmd-jezero-sample-01",
                probeId,
                CommandType.COLLECT_SAMPLE,
                "{\"target\":\"rock_core_alpha\"}",
                baseTime
        );
        ProbeCommand duplicateCommand = ProbeCommand.createNew(
                "CMD-JEZERO-SAMPLE-01",
                probeId,
                CommandType.COLLECT_SAMPLE,
                "{\"target\":\"rock_core_alpha\"}",
                baseTime.plusSeconds(5)
        );

        boolean firstAccepted = probe.enqueueCommand(firstCommand, baseTime.plusSeconds(1));
        boolean duplicateAccepted = probe.enqueueCommand(duplicateCommand, baseTime.plusSeconds(6));

        assertTrue(firstAccepted);
        assertFalse(duplicateAccepted);
        assertEquals(1, probe.getCommandQueue().size());
        assertEquals(2, probe.getCommunicationHistory().size());
        assertTrue(probe.getCommunicationHistory().get(1).duplicate());
    }

    @Test
    @DisplayName("Deve reter comandos na fila enquanto sonda estiver OFFLINE e executá-los após reconexão")
    void shouldHoldQueuedCommandsWhileOfflineAndExecuteWhenSignalRestored() {
        ProbeCommand moveCommand = ProbeCommand.createNew(
                "cmd-move-delta-01",
                probeId,
                CommandType.MOVE_TO_COORDINATES,
                "{\"lat\":18.4500,\"lon\":77.4600}",
                baseTime
        );

        probe.markOffline(baseTime.plusSeconds(10), "Tempestade de areia severa em Jezero Crater");
        assertEquals(OperationalState.OFFLINE, probe.getOperationalState());

        assertTrue(probe.enqueueCommand(moveCommand, baseTime.plusSeconds(20)));
        assertTrue(probe.executeNextQueuedCommand(baseTime.plusSeconds(25)).isEmpty());
        assertEquals(CommandStatus.QUEUED, probe.getCommandQueue().getFirst().getStatus());

        probe.restoreSignal(baseTime.plusSeconds(120));
        assertEquals(OperationalState.NOMINAL, probe.getOperationalState());

        Optional<ProbeCommand> executed = probe.executeNextQueuedCommand(baseTime.plusSeconds(125));
        assertTrue(executed.isPresent());
        assertEquals(CommandStatus.EXECUTED, executed.get().getStatus());
        assertEquals(85 - CommandType.MOVE_TO_COORDINATES.getEstimatedBatteryCost(), probe.getBatteryLevel());
    }

    @Test
    @DisplayName("Deve reconciliar telemetria fora de ordem sem sobrescrever estado mais recente e ignorar duplicatas")
    void shouldReconcileOutOfOrderTelemetryAndIgnoreDuplicatePackets() {
        SpatialCoordinates coordsSeq1 = new SpatialCoordinates(18.4450, 77.4510, 0.0, 0.5, CelestialZone.MARS_SURFACE);
        SpatialCoordinates coordsSeq2Delayed = new SpatialCoordinates(18.4460, 77.4520, 0.1, 1.0, CelestialZone.MARS_SURFACE);
        SpatialCoordinates coordsSeq3Newest = new SpatialCoordinates(18.4500, 77.4580, 0.2, 1.4, CelestialZone.MARS_SURFACE);

        TelemetryPacket packet1 = new TelemetryPacket(
                "pkt-001", probeId, 1L, baseTime.plusSeconds(10),
                coordsSeq1, 82, initialSensors, OperationalState.NOMINAL
        );
        TelemetryPacket packet3ArrivedEarly = new TelemetryPacket(
                "pkt-003", probeId, 3L, baseTime.plusSeconds(30),
                coordsSeq3Newest, 76, initialSensors, OperationalState.NOMINAL
        );
        TelemetryPacket packet2ArrivedLate = new TelemetryPacket(
                "pkt-002", probeId, 2L, baseTime.plusSeconds(20),
                coordsSeq2Delayed, 79, initialSensors, OperationalState.NOMINAL
        );
        TelemetryPacket packet3Duplicate = new TelemetryPacket(
                "pkt-003", probeId, 3L, baseTime.plusSeconds(30),
                coordsSeq3Newest, 76, initialSensors, OperationalState.NOMINAL
        );

        assertEquals(TelemetryApplyOutcome.APPLIED_IN_ORDER,
                probe.applyTelemetry(packet1, baseTime.plusSeconds(190)));
        assertEquals(TelemetryApplyOutcome.APPLIED_IN_ORDER,
                probe.applyTelemetry(packet3ArrivedEarly, baseTime.plusSeconds(210)));

        // Pacote 2 chega atrasado depois do pacote 3: não deve regredir a bateria para 79 nem coordenadas para seq 2
        assertEquals(TelemetryApplyOutcome.RECORDED_OUT_OF_ORDER_STALE,
                probe.applyTelemetry(packet2ArrivedLate, baseTime.plusSeconds(225)));
        assertEquals(3L, probe.getLastTelemetrySequence());
        assertEquals(76, probe.getBatteryLevel());
        assertEquals(coordsSeq3Newest, probe.getCoordinates());

        // Pacote 3 retransmitido pelo relay orbital: deve ser ignorado como duplicata
        assertEquals(TelemetryApplyOutcome.IGNORED_DUPLICATE,
                probe.applyTelemetry(packet3Duplicate, baseTime.plusSeconds(230)));

        CommunicationLogEntry staleLog = probe.getCommunicationHistory().get(2);
        assertTrue(staleLog.outOfOrder());
        assertFalse(staleLog.duplicate());

        CommunicationLogEntry duplicateLog = probe.getCommunicationHistory().get(3);
        assertTrue(duplicateLog.duplicate());
    }

    @Test
    @DisplayName("Deve entrar automaticamente em LOW_POWER e SAFE_MODE conforme limites críticos de bateria")
    void shouldTransitionAutomaticallyToLowPowerAndSafeModeBasedOnBatteryThresholds() {
        TelemetryPacket lowBatteryPacket = new TelemetryPacket(
                "pkt-low-bat", probeId, 1L, baseTime.plusSeconds(15),
                initialCoordinates, 18, initialSensors, OperationalState.NOMINAL
        );
        probe.applyTelemetry(lowBatteryPacket, baseTime.plusSeconds(195));
        assertEquals(OperationalState.LOW_POWER, probe.getOperationalState());

        TelemetryPacket criticalBatteryPacket = new TelemetryPacket(
                "pkt-crit-bat", probeId, 2L, baseTime.plusSeconds(30),
                initialCoordinates, 4, initialSensors, OperationalState.NOMINAL
        );
        probe.applyTelemetry(criticalBatteryPacket, baseTime.plusSeconds(210));
        assertEquals(OperationalState.SAFE_MODE, probe.getOperationalState());
    }

    @Test
    @DisplayName("Deve mover comando para DEAD_LETTER ao atingir limite máximo de retentativas")
    void shouldTransitionCommandToDeadLetterAfterMaxRetries() {
        ProbeCommand command = ProbeCommand.createNew(
                "cmd-deep-scan-01",
                probeId,
                CommandType.SCAN_DEEP_SPACE_SIGNAL,
                "{\"frequencyMhz\":1420.405}",
                baseTime
        );

        assertEquals(CommandStatus.FAILED_RETRYING, command.registerDeliveryFailure(baseTime.plusSeconds(10)));
        assertEquals(CommandStatus.FAILED_RETRYING, command.registerDeliveryFailure(baseTime.plusSeconds(20)));
        assertEquals(CommandStatus.DEAD_LETTER, command.registerDeliveryFailure(baseTime.plusSeconds(30)));
        assertEquals(3, command.getAttemptCount());
        assertFalse(command.isPendingExecution());
    }

    @Test
    @DisplayName("Deve validar invariantes físicas de coordenadas e sensores incluindo NaN e infinito")
    void shouldValidatePhysicalInvariantsOnValueObjects() {
        assertThrows(DomainValidationException.class, () ->
                new SpatialCoordinates(95.0, 10.0, 0.0, 10.0, CelestialZone.MARS_SURFACE));
        assertThrows(DomainValidationException.class, () ->
                new SpatialCoordinates(Double.NaN, 10.0, 0.0, 10.0, CelestialZone.MARS_SURFACE));
        assertThrows(DomainValidationException.class, () ->
                new SensorReading(-300.0, 0.1, -90.0, false));
        assertThrows(DomainValidationException.class, () ->
                new SensorReading(-50.0, 0.1, Double.POSITIVE_INFINITY, false));
    }
}
