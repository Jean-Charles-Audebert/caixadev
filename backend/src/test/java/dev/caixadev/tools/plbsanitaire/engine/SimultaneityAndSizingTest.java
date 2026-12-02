package dev.caixadev.tools.plbsanitaire.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class SimultaneityAndSizingTest {

    @Test
    void dtuCoefficient() {
        assertThat(Simultaneity.coefficient(1)).isEqualTo(1.0);
        assertThat(Simultaneity.coefficient(2)).isCloseTo(0.8, within(1e-12));
        assertThat(Simultaneity.coefficient(10)).isCloseTo(0.8 / 3, within(1e-12));
        assertThat(Simultaneity.coefficient(101)).isCloseTo(0.08, within(1e-12));
        assertThatThrownBy(() -> Simultaneity.coefficient(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void probableFlowOfABathroomAndKitchen() {
        // Evier 0,20 + lavabo 0,20 + douche 0,20 + WC 0,12 + lave-linge 0,20 = 0,92 l/s, x = 5, y = 0,4.
        Simultaneity.Result r = Simultaneity.probableFlow(List.of(
                ApplianceGroup.of(Appliance.KITCHEN_SINK, 1),
                ApplianceGroup.of(Appliance.WASHBASIN, 1),
                ApplianceGroup.of(Appliance.SHOWER, 1),
                ApplianceGroup.of(Appliance.WC_CISTERN, 1),
                ApplianceGroup.of(Appliance.WASHING_MACHINE, 1)), null);
        assertThat(r.applianceCount()).isEqualTo(5);
        assertThat(Units.m3sToLs(r.baseFlowSumM3s())).isCloseTo(0.92, within(1e-12));
        assertThat(r.coefficient()).isCloseTo(0.4, within(1e-12));
        assertThat(Units.m3sToLs(r.probableFlowM3s())).isCloseTo(0.368, within(1e-12));
        assertThat(r.imposed()).isFalse();
    }

    @Test
    void imposedCoefficientAppliesFromTwoAppliances() {
        Simultaneity.Result many = Simultaneity.probableFlow(
                List.of(ApplianceGroup.custom("Robinet labo", Units.lsToM3s(0.1), 4)), Simultaneity.Rule.imposed(0.5));
        assertThat(many.coefficient()).isEqualTo(0.5);
        assertThat(many.imposed()).isTrue();
        assertThat(Units.m3sToLs(many.probableFlowM3s())).isCloseTo(0.2, within(1e-12));

        Simultaneity.Result one = Simultaneity.probableFlow(List.of(ApplianceGroup.of(Appliance.BATHTUB, 1)), Simultaneity.Rule.imposed(0.5));
        assertThat(one.coefficient()).isEqualTo(1.0);
        assertThat(one.imposed()).isFalse();

        assertThatThrownBy(() -> Simultaneity.probableFlow(List.of(ApplianceGroup.of(Appliance.SHOWER, 2)), Simultaneity.Rule.imposed(1.5)))
                .hasMessageContaining("coefficient");
    }

    @Test
    void factorScalesTheDtuFormulaSectionBySectionCappedAtOne() {
        // Hotel : 1,25 x 0,8 / racine(x - 1) = 1 / racine(x - 1).
        Simultaneity.Rule hotel = Simultaneity.Rule.factor(1.25);
        for (int x : new int[]{3, 5, 8, 16}) {
            Simultaneity.Result r = Simultaneity.of(x, Units.lsToM3s(0.2 * x), hotel);
            assertThat(r.coefficient()).as("x=%d", x).isCloseTo(1 / Math.sqrt(x - 1.0), within(1e-12));
            assertThat(r.factor()).isEqualTo(1.25);
            assertThat(r.imposed()).isFalse();
        }
        // x = 2 : 1,25 x 0,8 = 1 ; x = 1 : 1 (plafond).
        assertThat(Simultaneity.of(2, 4e-4, hotel).coefficient()).isCloseTo(1.0, within(1e-12));
        assertThat(Simultaneity.of(1, 2e-4, Simultaneity.Rule.factor(2.0)).coefficient()).isEqualTo(1.0);
        assertThat(Simultaneity.of(16, 3.2e-3, hotel).probableFlowM3s()).isCloseTo(3.2e-3 / Math.sqrt(15), within(1e-15));
        // Sans regle : DTU, facteur 1.
        assertThat(Simultaneity.of(16, 3.2e-3, null).factor()).isEqualTo(1.0);
    }

    @Test
    void ruleParametersAreExclusiveAndBounded() {
        assertThatThrownBy(() -> new Simultaneity.Rule(0.5, 1.25)).hasMessageContaining("s'excluent");
        assertThatThrownBy(() -> Simultaneity.Rule.factor(0)).hasMessageContaining("facteur");
        assertThatThrownBy(() -> Simultaneity.Rule.factor(11)).hasMessageContaining("facteur");
    }

    @Test
    void sizingPicksSmallestPipeUnderMaxVelocity() {
        // 0,368 l/s, vitesse maxi 1,5 m/s, cuivre : 16x1 (DI 14) -> 2,39 m/s ; 18x1 (DI 16) -> 1,83 ; 22x1 (DI 20) -> 1,17.
        Sizing.Result r = Sizing.size(Units.lsToM3s(0.368), PipeMaterial.COPPER.sizes(),
                PipeMaterial.COPPER.roughnessM(), new Sizing.Criteria(1.5, null), Water.COLD);
        assertThat(r.pipe().designation()).isEqualTo("22x1");
        assertThat(r.velocityMs()).isCloseTo(0.368e-3 / (Math.PI * 0.02 * 0.02 / 4), within(1e-9));
        assertThat(r.limitedBy()).isEqualTo(Sizing.LimitedBy.VELOCITY);
    }

    @Test
    void sizingCanBeLimitedByPressureDrop() {
        Sizing.Result byVelocity = Sizing.size(Units.lsToM3s(0.368), PipeMaterial.COPPER.sizes(),
                PipeMaterial.COPPER.roughnessM(), new Sizing.Criteria(3.0, null), Water.COLD);
        Sizing.Result byDrop = Sizing.size(Units.lsToM3s(0.368), PipeMaterial.COPPER.sizes(),
                PipeMaterial.COPPER.roughnessM(), new Sizing.Criteria(3.0, 300.0), Water.COLD);
        assertThat(byVelocity.pipe().innerDiameterM()).isLessThan(byDrop.pipe().innerDiameterM());
        assertThat(byDrop.limitedBy()).isEqualTo(Sizing.LimitedBy.PRESSURE_DROP);
        assertThat(byDrop.pressureDropPaPerM()).isLessThanOrEqualTo(300.0);
    }

    @Test
    void smallestPipeNeedsNoLimit() {
        Sizing.Result r = Sizing.size(Units.lsToM3s(0.05), PipeMaterial.PEX.sizes(), PipeMaterial.PEX.roughnessM(),
                new Sizing.Criteria(2.0, null), Water.COLD);
        assertThat(r.pipe().designation()).isEqualTo("12x1.1");
        assertThat(r.limitedBy()).isNull();
    }

    @Test
    void sizingFailsWhenSeriesIsTooSmall() {
        assertThatThrownBy(() -> Sizing.size(Units.lsToM3s(5), PipeMaterial.PEX.sizes(), PipeMaterial.PEX.roughnessM(),
                new Sizing.Criteria(1.0, null), Water.COLD))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("aucun tube")
                .hasMessageContaining("32x2.9");
    }

    @Test
    void catalogueSeriesAreSortedAndConsistent() {
        for (PipeMaterial m : PipeMaterial.values()) {
            List<PipeSize> sizes = m.sizes();
            for (int i = 1; i < sizes.size(); i++) {
                assertThat(sizes.get(i).innerDiameterM()).as(m + " trie").isGreaterThan(sizes.get(i - 1).innerDiameterM());
            }
            assertThat(m.roughnessM()).isPositive();
        }
        for (Appliance a : Appliance.values()) {
            assertThat(a.baseFlowLs()).as(a.name()).isPositive();
        }
    }
}
