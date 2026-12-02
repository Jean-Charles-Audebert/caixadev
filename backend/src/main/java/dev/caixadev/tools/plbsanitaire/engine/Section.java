package dev.caixadev.tools.plbsanitaire.engine;

import java.util.List;

/**
 * Troncon de canalisation a debit constant.
 *
 * @param flowM3s                    debit, m3/s
 * @param lengthM                    longueur developpee, m (0 admis : organe seul)
 * @param pipe                       dimension du tube
 * @param roughnessM                 rugosite absolue, m (voir {@link PipeMaterial})
 * @param fittings                   raccords et organes (peut etre vide)
 * @param singularAllowanceFraction  majoration forfaitaire des pertes singulieres,
 *                                   en fraction de la perte lineique (0,15 pour 15 %),
 *                                   cumulee avec les raccords saisis
 */
public record Section(double flowM3s, double lengthM, PipeSize pipe, double roughnessM, List<Fitting> fittings,
                      double singularAllowanceFraction) {

    public Section {
        Units.requirePositive(flowM3s, "debit");
        Units.requireNonNegative(lengthM, "longueur");
        Units.requireNonNegative(roughnessM, "rugosite");
        Units.requireNonNegative(singularAllowanceFraction, "majoration forfaitaire");
        if (pipe == null) {
            throw new IllegalArgumentException("dimension du tube obligatoire");
        }
        fittings = fittings == null ? List.of() : List.copyOf(fittings);
    }

    /** Calcule le troncon pour l'eau donnee. */
    public SectionResult calculate(Water water) {
        double d = pipe.innerDiameterM();
        double velocity = pipe.velocity(flowM3s);
        double dynamic = water.dynamicPressure(velocity);
        double re = Friction.reynolds(velocity, d, water);
        double lambda = Friction.frictionFactor(re, roughnessM, d);
        double perMeter = Friction.pressureDropPerMeter(lambda, d, dynamic);
        double linear = perMeter * lengthM;
        double allowance = linear * singularAllowanceFraction;

        List<SectionResult.FittingResult> details = fittings.stream()
                .map(f -> new SectionResult.FittingResult(f.label(), f.pressureDrop(dynamic)))
                .toList();
        double singular = details.stream().mapToDouble(SectionResult.FittingResult::pressureDropPa).sum() + allowance;

        return new SectionResult(velocity, dynamic, re, Friction.regime(re), lambda, perMeter, linear, allowance,
                singular, linear + singular, details);
    }
}
