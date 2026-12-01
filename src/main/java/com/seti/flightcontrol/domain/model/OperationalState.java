package com.seti.flightcontrol.domain.model;

public enum OperationalState {
    NOMINAL(true),
    EXECUTING_COMMAND(true),
    LOW_POWER(true),
    SAFE_MODE(false),
    OFFLINE(false);

    private final boolean acceptsActiveCommands;

    OperationalState(boolean acceptsActiveCommands) {
        this.acceptsActiveCommands = acceptsActiveCommands;
    }

    public boolean canExecuteCommandsImmediately() {
        return acceptsActiveCommands;
    }
}
