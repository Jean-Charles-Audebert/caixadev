package dev.caixadev.tools.plbsanitaire.engine;

/**
 * Appareils identiques desservis par un troncon.
 *
 * @param label       libelle repris dans les resultats
 * @param baseFlowM3s debit de base d'un appareil, m3/s
 * @param count       nombre d'appareils (au moins 1)
 */
public record ApplianceGroup(String label, double baseFlowM3s, int count) {

    public ApplianceGroup {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("libelle d'appareil obligatoire");
        }
        Units.requirePositive(baseFlowM3s, "debit de base de l'appareil " + label);
        if (count < 1) {
            throw new IllegalArgumentException("nombre d'appareils " + label + " : au moins 1 (recu : " + count + ")");
        }
    }

    /** Appareils du tableau NF DTU 60.11. */
    public static ApplianceGroup of(Appliance appliance, int count) {
        if (appliance == null) {
            throw new IllegalArgumentException("type d'appareil obligatoire");
        }
        return new ApplianceGroup(appliance.label(), appliance.baseFlowM3s(), count);
    }

    /** Appareil hors tableau, debit de base saisi (donnee fabricant, CCTP...). */
    public static ApplianceGroup custom(String label, double baseFlowM3s, int count) {
        return new ApplianceGroup(label, baseFlowM3s, count);
    }

    /** Somme des debits de base du groupe, m3/s. */
    public double totalBaseFlowM3s() {
        return baseFlowM3s * count;
    }
}
