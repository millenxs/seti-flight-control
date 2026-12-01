package com.seti.flightcontrol.domain.exception;

import com.seti.flightcontrol.domain.model.OperationalState;

public class InvalidProbeStateTransitionException extends RuntimeException {

    public InvalidProbeStateTransitionException(
            OperationalState currentState,
            OperationalState targetState,
            String reason
    ) {
        super("Transição de estado inválida de %s para %s: %s".formatted(currentState, targetState, reason));
    }
}
