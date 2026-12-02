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
 *   <li>Pratique du bureau d'etudes pour un hotel, un ERP... ({@link Rule}) :
 *       <ul>
 *         <li>soit un coefficient impose, unique, applique des deux appareils ;</li>
 *         <li>soit un facteur applique a la formule du DTU, troncon par troncon,
 *             le resultat etant plafonne a 1 (ex. hotel : 1,25 x 0,8 / sqrt(x - 1)
 *             = 1 / sqrt(x - 1)).</li>
 *       </ul></li>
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
     * Regle de calcul du coefficient. Les deux parametres s'excluent ; tous deux
     * absents : formule du DTU ({@link #DTU}).
     *
     * @param imposedCoefficient coefficient impose, ]0 ; 1]
     * @param factor             facteur applique a la formule du DTU, ]0 ; 10]
     */
    public record Rule(Double imposedCoefficient, Double factor) {

        public static final Rule DTU = new Rule(null, null);

        public Rule {
            if (imposedCoefficient != null && factor != null) {
                throw new IllegalArgumentException("coefficient impose et facteur sur la formule du DTU s'excluent : "
                        + "n'en saisir qu'un");
            }
            if (imposedCoefficient != null && !(imposedCoefficient > 0 && imposedCoefficient <= 1)) {
                throw new IllegalArgumentException("coefficient de simultaneite impose hors domaine ]0 ; 1] : "
                        + imposedCoefficient);
            }
            if (factor != null && !(factor > 0 && factor <= 10)) {
                throw new IllegalArgumentException("facteur sur le coefficient du DTU hors domaine ]0 ; 10] : " + factor);
            }
        }

        public static Rule imposed(double coefficient) {
            return new Rule(coefficient, null);
        }

        public static Rule factor(double factor) {
            return new Rule(null, factor);
        }
    }

    /**
     * @param applianceCount       nombre total d'appareils x
     * @param baseFlowSumM3s       somme des debits de base, m3/s
     * @param coefficient          coefficient y retenu
     * @param imposed              {@code true} si y a ete impose
     * @param factor               facteur applique a la formule du DTU (1 sans facteur)
     * @param probableFlowM3s      debit probable, m3/s
     */
    public record Result(int applianceCount, double baseFlowSumM3s, double coefficient, boolean imposed,
                         double factor, double probableFlowM3s) {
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
     * @param groups appareils desservis (au moins un)
     * @param rule   regle du coefficient ({@code null} : formule du DTU)
     */
    public static Result probableFlow(List<ApplianceGroup> groups, Rule rule) {
        if (groups == null || groups.isEmpty()) {
            throw new IllegalArgumentException("au moins un appareil est necessaire pour un debit probable");
        }
        int x = groups.stream().mapToInt(ApplianceGroup::count).sum();
        double sum = groups.stream().mapToDouble(ApplianceGroup::totalBaseFlowM3s).sum();
        return of(x, sum, rule);
    }

    static Result of(int applianceCount, double baseFlowSumM3s, Rule rule) {
        Rule r = rule == null ? Rule.DTU : rule;
        double dtu = coefficient(applianceCount);
        if (r.imposedCoefficient() != null && applianceCount > 1) {
            double y = r.imposedCoefficient();
            return new Result(applianceCount, baseFlowSumM3s, y, true, 1.0, y * baseFlowSumM3s);
        }
        double factor = r.factor() == null ? 1.0 : r.factor();
        double y = Math.min(1.0, factor * dtu);
        return new Result(applianceCount, baseFlowSumM3s, y, false, factor, y * baseFlowSumM3s);
    }
}
