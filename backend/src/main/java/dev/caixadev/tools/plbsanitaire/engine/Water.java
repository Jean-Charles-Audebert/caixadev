package dev.caixadev.tools.plbsanitaire.engine;

/**
 * Eau liquide a pression atmospherique, a la temperature donnee.
 *
 * <p>Masse volumique et viscosite dynamique tabulees de 0 a 100 degC, pas de
 * 10 K, interpolation lineaire. Source : IAPWS-95 (masse volumique) et
 * IAPWS 2008 (viscosite), valeurs a 0,101325 MPa publiees par le NIST
 * Chemistry WebBook (« Thermophysical Properties of Fluid Systems »).
 * A RELIRE (ADR-0013, point 5) : valeurs saisies sans la table sous les yeux.
 * L'effet de la pression de service (quelques bar) sur ces grandeurs est
 * negligeable pour un calcul de perte de charge.
 *
 * @param temperatureC temperature, degC (0 a 100)
 */
public record Water(double temperatureC) {

    /** Eau froide par defaut (ADR-0013) : 10 degC. */
    public static final Water COLD = new Water(10);

    private static final double[] T_C = {0, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100};
    private static final double[] RHO = {999.84, 999.70, 998.21, 995.65, 992.22, 988.03, 983.20, 977.76, 971.79,
            965.31, 958.35};
    /** Viscosite dynamique, mPa.s. */
    private static final double[] MU_MPAS = {1.792, 1.306, 1.002, 0.7972, 0.6527, 0.5465, 0.4660, 0.4035,
            0.3540, 0.3142, 0.2816};

    public Water {
        if (!(temperatureC >= 0 && temperatureC <= 100)) {
            throw new IllegalArgumentException("temperature de l'eau hors domaine [0 ; 100] degC : " + temperatureC);
        }
    }

    /** Masse volumique, kg/m3. */
    public double density() {
        return interpolate(RHO);
    }

    /** Viscosite dynamique, Pa.s. */
    public double dynamicViscosity() {
        return interpolate(MU_MPAS) / 1000.0;
    }

    /** Viscosite cinematique, m2/s. */
    public double kinematicViscosity() {
        return dynamicViscosity() / density();
    }

    /** Pression dynamique {@code rho v^2 / 2}, Pa. */
    public double dynamicPressure(double velocityMs) {
        return 0.5 * density() * velocityMs * velocityMs;
    }

    /** Pression hydrostatique d'une colonne d'eau de hauteur donnee, Pa. */
    public double hydrostaticPressure(double heightM) {
        return density() * Units.GRAVITY * heightM;
    }

    private double interpolate(double[] values) {
        int i = (int) Math.min(Math.floor(temperatureC / 10.0), T_C.length - 2);
        double t = (temperatureC - T_C[i]) / (T_C[i + 1] - T_C[i]);
        return values[i] + t * (values[i + 1] - values[i]);
    }
}
