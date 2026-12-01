package com.seti.flightcontrol.domain.model;

public enum TelemetryApplyOutcome {
    APPLIED_IN_ORDER,
    RECORDED_OUT_OF_ORDER_STALE,
    IGNORED_DUPLICATE
}
