package dev.caixadev.tools.plbsanitaire.engine;

/** Conversions d'unites usuelles en plomberie vers le SI, et controles. */
public final class Units {

    /** Acceleration de la pesanteur normale, m/s2 (CGPM 1901, valeur conventionnelle). */
    public static final double GRAVITY = 9.80665;

    private static final double PA_PER_BAR = 1.0e5;

    private Units() {
    }

    public static double lsToM3s(double ls) {
        return ls / 1000.0;
    }

    public static double m3sToLs(double m3s) {
        return m3s * 1000.0;
    }

    public static double mmToM(double mm) {
        return mm / 1000.0;
    }

    public static double mToMm(double m) {
        return m * 1000.0;
    }

    public static double barToPa(double bar) {
        return bar * PA_PER_BAR;
    }

    public static double paToBar(double pa) {
        return pa / PA_PER_BAR;
    }

    static double requirePositive(double value, String name) {
        if (!(value > 0) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(name + " doit etre strictement positif (recu : " + value + ")");
        }
        return value;
    }

    static double requireNonNegative(double value, String name) {
        if (!(value >= 0) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(name + " doit etre positif ou nul (recu : " + value + ")");
        }
        return value;
    }

    static double requireFinite(double value, String name) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new IllegalArgumentException(name + " doit etre un nombre fini (recu : " + value + ")");
        }
        return value;
    }
}
