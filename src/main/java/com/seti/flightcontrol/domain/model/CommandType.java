package com.seti.flightcontrol.domain.model;

public enum CommandType {
    MOVE_TO_COORDINATES(12),
    COLLECT_SAMPLE(15),
    SCAN_DEEP_SPACE_SIGNAL(10),
    RECHARGE_SOLAR_ARRAYS(0),
    ENTER_SAFE_MODE(1),
    RESUME_NOMINAL(2);

    private final int estimatedBatteryCost;

    CommandType(int estimatedBatteryCost) {
        this.estimatedBatteryCost = estimatedBatteryCost;
    }

    public int getEstimatedBatteryCost() {
        return estimatedBatteryCost;
    }
}
