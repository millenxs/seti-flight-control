package com.seti.flightcontrol.domain.model;

import com.seti.flightcontrol.domain.exception.DomainValidationException;

public record SensorReading(
        double temperatureCelsius,
        double radiationMillisieverts,
        double signalStrengthDbm,
        boolean anomalyDetected
) {
    private static final double ABSOLUTE_ZERO_CELSIUS = -273.15;
    private static final double MIN_RADIATION_MSV = 0.0;

    public SensorReading {
        if (!Double.isFinite(temperatureCelsius) || temperatureCelsius < ABSOLUTE_ZERO_CELSIUS) {
            throw new DomainValidationException("Temperatura deve ser finita e não inferior ao zero absoluto (-273.15 °C)");
        }
        if (!Double.isFinite(radiationMillisieverts) || radiationMillisieverts < MIN_RADIATION_MSV) {
            throw new DomainValidationException("Nível de radiação deve ser finito e não pode ser negativo");
        }
        if (!Double.isFinite(signalStrengthDbm)) {
            throw new DomainValidationException("Potência de sinal (dBm) deve ser um valor numérico finito");
        }
    }
}
