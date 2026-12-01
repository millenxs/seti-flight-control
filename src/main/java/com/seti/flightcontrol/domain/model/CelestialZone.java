package com.seti.flightcontrol.domain.model;

public enum CelestialZone {
    MARS_SURFACE("Superfície de Marte", 180_000L),
    MARS_ORBIT("Órbita de Marte", 160_000L),
    ASTEROID_BELT("Cinturão de Asteroides", 900_000L),
    JUPITER_SYSTEM("Sistema Joviano", 2_400_000L),
    DEEP_SPACE_KUIPER("Espaço Profundo / Cinturão de Kuiper", 14_400_000L);

    private final String displayName;
    private final long nominalSignalDelayMillis;

    CelestialZone(String displayName, long nominalSignalDelayMillis) {
        this.displayName = displayName;
        this.nominalSignalDelayMillis = nominalSignalDelayMillis;
    }

    public String getDisplayName() {
        return displayName;
    }

    public long getNominalSignalDelayMillis() {
        return nominalSignalDelayMillis;
    }
}
