package dev.caixadev.tools.plbsanitaire.engine;

import java.util.List;

/**
 * Debit probable d'un ensemble d'appareils.
 *
 * <p>Source : NF DTU 60.11 P1-1 (aout 2013) : {@code Qp = y . Somme(qb)},
 * coefficient de simultaneite {@code y = 0,8 / sqrt(x - 1)}, {@code x} etant
 * le nombre d'appareils desservis.
 *
 * <ul>
 *   <li>Un seul appareil : la formule n'est pas definie ; {@code y = 1}
 *       (l'appareil debite son debit de base).</li>
 *   <li>Le coefficient peut etre impose (pratique du bureau d'etudes pour un
 *       hotel, un ERP...) ; il s'applique alors des deux appareils.</li>
 * </ul>
 * A RELIRE (ADR-0013, point 2) : domaine d'application de la formule et
 * regles complementaires eventuelles de la norme (plancher, appareils exclus
 * du decompte), non modelisees ici.
 */
public final class Simultaneity {

    public static final String SOURCE = "NF DTU 60.11 P1-1 (aout 2013), y = 0,8 / racine(x - 1)";

    private Simultaneity() {
    }

    /**
     * @param applianceCount       nombre total d'appareils x
     * @param baseFlowSumM3s       somme des debits de base, m3/s
     * @param coefficient          coefficient y retenu
     * @param imposed              {@code true} si y a ete impose
     * @param probableFlowM3s      debit probable, m3/s
     */
    public record Result(int applianceCount, double baseFlowSumM3s, double coefficient, boolean imposed,
                         double probableFlowM3s) {
    }

    /** Coefficient de simultaneite du DTU 60.11 pour x appareils. */
    public static double coefficient(int applianceCount) {
        if (applianceCount < 1) {
            throw new IllegalArgumentException("au moins un appareil (recu : " + applianceCount + ")");
        }
        if (applianceCount == 1) {
            return 1.0;
        }
        return Math.min(1.0, 0.8 / Math.sqrt(applianceCount - 1.0));
    }

    /**
     * Debit probable.
     *
     * @param groups              appareils desservis (au moins un)
     * @param imposedCoefficient  coefficient impose, ou {@code null} pour la formule du DTU
     */
    public static Result probableFlow(List<ApplianceGroup> groups, Double imposedCoefficient) {
        if (groups == null || groups.isEmpty()) {
            throw new IllegalArgumentException("au moins un appareil est necessaire pour un debit probable");
        }
        int x = groups.stream().mapToInt(ApplianceGroup::count).sum();
        double sum = groups.stream().mapToDouble(ApplianceGroup::totalBaseFlowM3s).sum();
        return of(x, sum, imposedCoefficient);
    }

    static Result of(int applianceCount, double baseFlowSumM3s, Double imposedCoefficient) {
        if (imposedCoefficient != null && !(imposedCoefficient > 0 && imposedCoefficient <= 1)) {
            throw new IllegalArgumentException("coefficient de simultaneite impose hors domaine ]0 ; 1] : "
                    + imposedCoefficient);
        }
        boolean imposed = imposedCoefficient != null && applianceCount > 1;
        double y = imposed ? imposedCoefficient : coefficient(applianceCount);
        return new Result(applianceCount, baseFlowSumM3s, y, imposed, y * baseFlowSumM3s);
    }
}
