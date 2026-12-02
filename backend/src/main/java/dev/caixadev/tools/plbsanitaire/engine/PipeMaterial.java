package dev.caixadev.tools.plbsanitaire.engine;

import java.util.List;
import java.util.Optional;

/**
 * Materiaux de canalisation, rugosite et serie de dimensions.
 *
 * <p>Les dimensions sont donnees en « diametre exterieur x epaisseur » (mm),
 * le diametre interieur en etant deduit. A RELIRE (ADR-0013, points 3 et 4) :
 * series et rugosites saisies sans les normes ni les documentations sous les
 * yeux. Un diametre interieur ou une rugosite saisis remplacent toujours le
 * catalogue.
 */
public enum PipeMaterial {

    /**
     * Cuivre ecroui. Dimensions : NF EN 1057 (designations francaises
     * courantes 10/12 a 40/42). Rugosite usuelle des tubes etires : 0,0015 mm.
     */
    COPPER("Cuivre (NF EN 1057)", 0.0015e-3, "NF EN 1057", List.of(
            PipeSize.of(12, 1.0), PipeSize.of(14, 1.0), PipeSize.of(16, 1.0), PipeSize.of(18, 1.0),
            PipeSize.of(22, 1.0), PipeSize.of(28, 1.0), PipeSize.of(32, 1.0), PipeSize.of(35, 1.0),
            PipeSize.of(42, 1.0))),
    /**
     * PER (PE-X). Dimensions : NF EN ISO 15875-2, serie courante en sanitaire.
     * Rugosite usuelle des fabricants : 0,007 mm.
     */
    PEX("PER (NF EN ISO 15875)", 0.007e-3, "NF EN ISO 15875-2", List.of(
            PipeSize.of(12, 1.1), PipeSize.of(16, 1.5), PipeSize.of(20, 1.9), PipeSize.of(25, 2.3),
            PipeSize.of(32, 2.9))),
    /**
     * Multicouche PE-X/Al/PE-X ou PE-RT/Al/PE-RT. Pas de norme dimensionnelle
     * unique : dimensions courantes des fabricants. Rugosite usuelle : 0,007 mm.
     */
    MULTILAYER("Multicouche (dimensions fabricant)", 0.007e-3, "dimensions courantes de fabricants", List.of(
            PipeSize.of(16, 2.0), PipeSize.of(20, 2.0), PipeSize.of(26, 3.0), PipeSize.of(32, 3.0),
            PipeSize.of(40, 3.5), PipeSize.of(50, 4.0), PipeSize.of(63, 4.5)));

    private final String label;
    private final double roughnessM;
    private final String sizeSource;
    private final List<PipeSize> sizes;

    PipeMaterial(String label, double roughnessM, String sizeSource, List<PipeSize> sizes) {
        this.label = label;
        this.roughnessM = roughnessM;
        this.sizeSource = sizeSource;
        this.sizes = List.copyOf(sizes);
    }

    public String label() {
        return label;
    }

    /** Rugosite absolue, m. */
    public double roughnessM() {
        return roughnessM;
    }

    public String sizeSource() {
        return sizeSource;
    }

    /** Serie de dimensions, par diametre interieur croissant. */
    public List<PipeSize> sizes() {
        return sizes;
    }

    /** Dimension de la serie, par sa designation ({@code 16x1.5}). */
    public Optional<PipeSize> size(String designation) {
        return sizes.stream().filter(s -> s.designation().equals(designation)).findFirst();
    }
}
