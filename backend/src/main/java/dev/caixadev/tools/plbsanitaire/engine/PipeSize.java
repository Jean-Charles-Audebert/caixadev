package dev.caixadev.tools.plbsanitaire.engine;

import java.util.Locale;

/**
 * Dimension de tube.
 *
 * @param designation    designation lisible ({@code 16x1.5}, ou {@code DI 13.6} pour un diametre saisi)
 * @param outerDiameterM diametre exterieur, m ({@code NaN} si seul le diametre interieur est connu)
 * @param innerDiameterM diametre interieur, m
 */
public record PipeSize(String designation, double outerDiameterM, double innerDiameterM) {

    public PipeSize {
        if (designation == null || designation.isBlank()) {
            throw new IllegalArgumentException("designation de tube obligatoire");
        }
        Units.requirePositive(innerDiameterM, "diametre interieur");
        if (!Double.isNaN(outerDiameterM) && !(outerDiameterM > innerDiameterM)) {
            throw new IllegalArgumentException("diametre exterieur inferieur ou egal au diametre interieur : "
                    + designation);
        }
    }

    /** Tube defini par son diametre exterieur et son epaisseur, en mm. */
    public static PipeSize of(double outerDiameterMm, double wallMm) {
        Units.requirePositive(outerDiameterMm, "diametre exterieur");
        Units.requirePositive(wallMm, "epaisseur");
        return new PipeSize(format(outerDiameterMm) + "x" + format(wallMm), Units.mmToM(outerDiameterMm),
                Units.mmToM(outerDiameterMm - 2 * wallMm));
    }

    /** Tube defini par son seul diametre interieur, en mm (hors catalogue). */
    public static PipeSize inner(double innerDiameterMm) {
        Units.requirePositive(innerDiameterMm, "diametre interieur");
        return new PipeSize("DI " + format(innerDiameterMm), Double.NaN, Units.mmToM(innerDiameterMm));
    }

    /** Section de passage, m2. */
    public double area() {
        return Math.PI * innerDiameterM * innerDiameterM / 4.0;
    }

    /** Vitesse moyenne pour un debit, m/s. */
    public double velocity(double flowM3s) {
        return flowM3s / area();
    }

    private static String format(double mm) {
        return mm == Math.rint(mm) ? Long.toString((long) mm) : String.format(Locale.ROOT, "%s", mm);
    }
}
