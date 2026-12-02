package dev.caixadev.tools.plbsanitaire.engine;

import java.util.List;

/**
 * Resultat du calcul d'un troncon.
 *
 * @param velocityMs               vitesse moyenne, m/s
 * @param dynamicPressurePa        pression dynamique, Pa
 * @param reynolds                 nombre de Reynolds
 * @param regime                   regime d'ecoulement
 * @param frictionFactor           coefficient de Darcy lambda
 * @param linearPressureDropPaPerM perte de charge lineique, Pa/m
 * @param linearPressureDropPa     perte de charge lineique x longueur, Pa
 * @param allowancePressureDropPa  majoration forfaitaire, Pa (incluse dans les pertes singulieres)
 * @param singularPressureDropPa   pertes singulieres (raccords, organes, majoration), Pa
 * @param totalPressureDropPa      perte de charge totale du troncon, Pa
 * @param fittings                 detail par raccord ou organe
 */
public record SectionResult(
        double velocityMs,
        double dynamicPressurePa,
        double reynolds,
        Friction.Regime regime,
        double frictionFactor,
        double linearPressureDropPaPerM,
        double linearPressureDropPa,
        double allowancePressureDropPa,
        double singularPressureDropPa,
        double totalPressureDropPa,
        List<FittingResult> fittings) {

    public record FittingResult(String label, double pressureDropPa) {
    }
}
