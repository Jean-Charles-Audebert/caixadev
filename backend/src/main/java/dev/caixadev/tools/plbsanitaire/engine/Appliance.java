package dev.caixadev.tools.plbsanitaire.engine;

/**
 * Appareils sanitaires et leur debit de base (debit minimal a assurer au
 * robinet).
 *
 * <p>Source : NF DTU 60.11 P1-1 (aout 2013), tableau des debits de base des
 * appareils. A RELIRE (ADR-0013, point 1) : valeurs et liste saisies sans la
 * norme sous les yeux. Un appareil absent de la liste se saisit par son debit
 * ({@link ApplianceGroup#custom}).
 */
public enum Appliance {

    KITCHEN_SINK("Evier, timbre d'office", 0.20),
    WASHBASIN("Lavabo", 0.20),
    COLLECTIVE_WASHBASIN_PER_TAP("Lavabo collectif (par jet)", 0.05),
    HAND_BASIN("Lave-mains", 0.10),
    BIDET("Bidet", 0.20),
    BATHTUB("Baignoire", 0.33),
    SHOWER("Douche", 0.20),
    TAP_1_2("Poste d'eau, robinet 1/2", 0.33),
    TAP_3_4("Poste d'eau, robinet 3/4", 0.42),
    WC_CISTERN("WC a reservoir de chasse", 0.12),
    WC_FLUSH_VALVE("WC a robinet de chasse", 1.50),
    URINAL_TAP("Urinoir a robinet individuel", 0.15),
    URINAL_SIPHONIC("Urinoir a action siphonique", 0.50),
    WASH_TUB("Bac a laver", 0.33),
    WASHING_MACHINE("Machine a laver le linge", 0.20),
    DISHWASHER("Machine a laver la vaisselle", 0.10);

    private final String label;
    private final double baseFlowLs;

    Appliance(String label, double baseFlowLs) {
        this.label = label;
        this.baseFlowLs = baseFlowLs;
    }

    public String label() {
        return label;
    }

    /** Debit de base, l/s (unite du tableau source). */
    public double baseFlowLs() {
        return baseFlowLs;
    }

    /** Debit de base, m3/s. */
    public double baseFlowM3s() {
        return Units.lsToM3s(baseFlowLs);
    }

    public static final String SOURCE = "NF DTU 60.11 P1-1 (aout 2013), debits de base des appareils";
}
