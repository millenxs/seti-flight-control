package com.seti.flightcontrol.domain.model;

public enum CommandStatus {
    QUEUED,
    DISPATCHED,
    ACKNOWLEDGED,
    EXECUTED,
    FAILED_RETRYING,
    DEAD_LETTER
}
