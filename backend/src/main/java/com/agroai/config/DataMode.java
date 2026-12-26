package com.agroai.config;

/**
 * Centrally controlled application data mode.
 * <ul>
 *   <li>{@link #PRODUCTION}: Real, verified sensor/external observations only. Never substitutes demo values.</li>
 *   <li>{@link #TESTING}: Combines real hardware readings (FC-28, DHT11) with existing demo provider values for
 *       missing AI inputs while strictly preserving actual source provenance metadata.</li>
 * </ul>
 */
public enum DataMode {
    PRODUCTION,
    TESTING;

    public static DataMode fromProperty(String raw) {
        if (raw == null || raw.isBlank()) {
            return PRODUCTION;
        }
        String normalized = raw.trim().toUpperCase();
        return "TESTING".equals(normalized) ? TESTING : PRODUCTION;
    }

    public boolean isTesting() {
        return this == TESTING;
    }
}
