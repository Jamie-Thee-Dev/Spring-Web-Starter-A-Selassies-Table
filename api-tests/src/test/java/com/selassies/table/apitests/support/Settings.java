package com.selassies.table.apitests.support;

/** Reads a setting from an environment variable, then a system property, then a default. */
final class Settings {

    private Settings() {
    }

    static String get(String name, String fallback) {
        String fromEnvironment = System.getenv(name);
        if (fromEnvironment != null && !fromEnvironment.isBlank()) {
            return fromEnvironment;
        }
        return System.getProperty(name, fallback);
    }
}
