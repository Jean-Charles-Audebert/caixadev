package dev.caixadev.tools.plbsanitaire.engine;

/**
 * Perte de charge singuliere portee par un troncon.
 *
 * <p>Aucune table de zeta n'est fournie en v1 (ADR-0013) : le zeta d'un
 * raccord se saisit ({@link CustomZeta}), rapporte a la pression dynamique du
 * troncon qui le porte ({@code dp = zeta . rho v^2 / 2}). Les organes
 * (compteur, clapet, filtre, reducteur, mitigeur...) se saisissent par leur
 * perte de charge fabricant au debit considere ({@link FixedPressureDrop}).
 */
public sealed interface Fitting {

    /** Libelle lisible, repris dans les resultats. */
    String label();

    /** Perte de charge pour la pression dynamique du troncon, Pa. */
    double pressureDrop(double dynamicPressurePa);

    /** Zeta saisi (catalogue fabricant, abaque du bureau d'etudes). */
    record CustomZeta(String label, double zeta) implements Fitting {
        public CustomZeta {
            if (label == null || label.isBlank()) {
                throw new IllegalArgumentException("libelle du raccord obligatoire");
            }
            Units.requireNonNegative(zeta, "zeta de " + label);
        }

        @Override
        public double pressureDrop(double dynamicPressurePa) {
            return zeta * dynamicPressurePa;
        }
    }

    /** Perte de charge fixe, Pa (donnee fabricant au debit du troncon). */
    record FixedPressureDrop(String label, double pressureDropPa) implements Fitting {
        public FixedPressureDrop {
            if (label == null || label.isBlank()) {
                throw new IllegalArgumentException("libelle de l'organe obligatoire");
            }
            Units.requireNonNegative(pressureDropPa, "perte de charge de " + label);
        }

        @Override
        public double pressureDrop(double dynamicPressurePa) {
            return pressureDropPa;
        }
    }
}
