package com.seti.flightcontrol.domain.model;

import com.seti.flightcontrol.domain.exception.DomainValidationException;

public record SpatialCoordinates(
        double latitude,
        double longitude,
        double altitudeKm,
        double velocityKmh,
        CelestialZone celestialZone
) {
    private static final double MIN_LATITUDE = -90.0;
    private static final double MAX_LATITUDE = 90.0;
    private static final double MIN_LONGITUDE = -180.0;
    private static final double MAX_LONGITUDE = 180.0;
    private static final double MIN_ALTITUDE_KM = -10.0;
    private static final double MIN_VELOCITY_KMH = 0.0;

    public SpatialCoordinates {
        if (!Double.isFinite(latitude) || latitude < MIN_LATITUDE || latitude > MAX_LATITUDE) {
            throw new DomainValidationException("Latitude espacial deve ser um número finito entre -90.0 e 90.0 graus");
        }
        if (!Double.isFinite(longitude) || longitude < MIN_LONGITUDE || longitude > MAX_LONGITUDE) {
            throw new DomainValidationException("Longitude espacial deve ser um número finito entre -180.0 e 180.0 graus");
        }
        if (!Double.isFinite(altitudeKm) || altitudeKm < MIN_ALTITUDE_KM) {
            throw new DomainValidationException("Altitude deve ser finita e não pode ser inferior a -10.0 km");
        }
        if (!Double.isFinite(velocityKmh) || velocityKmh < MIN_VELOCITY_KMH) {
            throw new DomainValidationException("Velocidade da sonda deve ser finita e não pode ser negativa");
        }
        if (celestialZone == null) {
            throw new DomainValidationException("Zona celeste da sonda é obrigatória");
        }
    }
}
