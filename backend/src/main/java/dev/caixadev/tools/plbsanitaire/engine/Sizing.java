package dev.caixadev.tools.plbsanitaire.engine;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Dimensionnement : plus petit tube d'une serie qui respecte la vitesse
 * maximale et, si elle est donnee, la perte de charge lineique maximale.
 *
 * <p>Aucune valeur par defaut n'est retenue pour ces criteres (ADR-0013) :
 * ils dependent du local (bruit), du reseau (colonne, distribution) et de la
 * pratique du bureau d'etudes.
 */
public final class Sizing {

    private Sizing() {
    }

    public enum LimitedBy { VELOCITY, PRESSURE_DROP }

    /**
     * @param maxVelocityMs           vitesse maximale, m/s
     * @param maxPressureDropPaPerM   perte de charge lineique maximale, Pa/m ({@code null} : non controlee)
     */
    public record Criteria(double maxVelocityMs, Double maxPressureDropPaPerM) {
        public Criteria {
            Units.requirePositive(maxVelocityMs, "vitesse maximale");
            if (maxPressureDropPaPerM != null) {
                Units.requirePositive(maxPressureDropPaPerM, "perte de charge lineique maximale");
            }
        }
    }

    /**
     * @param pipe                 tube retenu
     * @param velocityMs           vitesse, m/s
     * @param pressureDropPaPerM   perte de charge lineique, Pa/m
     * @param limitedBy            critere qui a ecarte le tube immediatement inferieur
     *                             ({@code null} si le plus petit tube de la serie convient)
     */
    public record Result(PipeSize pipe, double velocityMs, double pressureDropPaPerM, LimitedBy limitedBy) {
    }

    public static Result size(double flowM3s, List<PipeSize> series, double roughnessM, Criteria criteria,
                              Water water) {
        Units.requirePositive(flowM3s, "debit");
        Units.requireNonNegative(roughnessM, "rugosite");
        if (series == null || series.isEmpty()) {
            throw new IllegalArgumentException("serie de tubes vide");
        }
        if (criteria == null) {
            throw new IllegalArgumentException("criteres de dimensionnement obligatoires (vitesse maximale)");
        }
        List<PipeSize> sorted = series.stream().sorted(Comparator.comparingDouble(PipeSize::innerDiameterM)).toList();
        LimitedBy rejectedBy = null;
        for (PipeSize pipe : sorted) {
            SectionResult r = new Section(flowM3s, 1.0, pipe, roughnessM, List.of(), 0).calculate(water);
            if (r.velocityMs() > criteria.maxVelocityMs()) {
                rejectedBy = LimitedBy.VELOCITY;
                continue;
            }
            if (criteria.maxPressureDropPaPerM() != null
                    && r.linearPressureDropPaPerM() > criteria.maxPressureDropPaPerM()) {
                rejectedBy = LimitedBy.PRESSURE_DROP;
                continue;
            }
            return new Result(pipe, r.velocityMs(), r.linearPressureDropPaPerM(), rejectedBy);
        }
        PipeSize largest = sorted.get(sorted.size() - 1);
        throw new IllegalArgumentException(String.format(Locale.ROOT,
                "aucun tube de la serie ne convient pour %.3f l/s (plus grand : %s, vitesse %.2f m/s)",
                Units.m3sToLs(flowM3s), largest.designation(), largest.velocity(flowM3s)));
    }
}
