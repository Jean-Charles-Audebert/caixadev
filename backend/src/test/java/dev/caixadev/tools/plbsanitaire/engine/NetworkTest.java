package dev.caixadev.tools.plbsanitaire.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class NetworkTest {

    private static final double CU = PipeMaterial.COPPER.roughnessM();

    private static Network.Node node(String id, String parent, double length, double dz, PipeSize pipe,
                                     List<ApplianceGroup> appliances) {
        return new Network.Node(id, parent, length, dz, pipe, CU, List.of(), 0, appliances);
    }

    /** Colonne (racine, montee de 3 m) -> deux antennes : cuisine et salle d'eau. */
    private static List<Network.Node> dwelling(PipeSize trunk) {
        return List.of(
                node("COL", null, 5, 3, trunk, List.of()),
                node("CUIS", "COL", 4, 0, null, List.of(ApplianceGroup.of(Appliance.KITCHEN_SINK, 1),
                        ApplianceGroup.of(Appliance.DISHWASHER, 1))),
                node("SDE", "COL", 8, 1, null, List.of(ApplianceGroup.of(Appliance.WASHBASIN, 1),
                        ApplianceGroup.of(Appliance.SHOWER, 1), ApplianceGroup.of(Appliance.WC_CISTERN, 1))));
    }

    @Test
    void flowsAreProbableFlowsOfDownstreamAppliances() {
        Network.Result r = Network.calculate(new Network.Input(dwelling(PipeSize.of(22, 1)), Water.COLD, null,
                new Sizing.Criteria(1.5, null), PipeMaterial.COPPER.sizes(), null));

        Network.NodeResult col = r.sections().get(0);
        assertThat(col.id()).isEqualTo("COL");
        assertThat(col.flow().applianceCount()).isEqualTo(5);
        // Somme 0,20 + 0,10 + 0,20 + 0,20 + 0,12 = 0,82 l/s ; y = 0,8 / 2 = 0,4.
        assertThat(Units.m3sToLs(col.flow().probableFlowM3s())).isCloseTo(0.328, within(1e-12));
        assertThat(col.sizing()).isNull();
        assertThat(r.totalFlow()).isEqualTo(col.flow());

        Network.NodeResult cuis = r.sections().stream().filter(n -> n.id().equals("CUIS")).findFirst().orElseThrow();
        // x = 2 : y = 0,8 ; 0,30 x 0,8 = 0,24 l/s.
        assertThat(Units.m3sToLs(cuis.flow().probableFlowM3s())).isCloseTo(0.24, within(1e-12));
        assertThat(cuis.sizing()).isNotNull();
        assertThat(cuis.section().velocityMs()).isLessThanOrEqualTo(1.5);
    }

    @Test
    void pressuresAccumulateAlongPathsAndCriticalTerminalIsFound() {
        Network.Result r = Network.calculate(new Network.Input(dwelling(PipeSize.of(22, 1)), Water.COLD, null,
                new Sizing.Criteria(1.5, null), PipeMaterial.COPPER.sizes(), Units.barToPa(3.0)));

        Network.NodeResult col = r.sections().get(0);
        assertThat(col.hydrostaticPressurePa()).isCloseTo(Water.COLD.hydrostaticPressure(3), within(1e-9));
        assertThat(col.requiredOriginPressurePa())
                .isCloseTo(col.section().totalPressureDropPa() + col.hydrostaticPressurePa(), within(1e-9));

        for (Network.TerminalResult t : r.terminals()) {
            assertThat(t.path().get(0)).isEqualTo("COL");
            assertThat(t.requiredOriginPressurePa())
                    .isCloseTo(t.pressureDropPa() + t.hydrostaticPressurePa(), within(1e-9));
            assertThat(t.residualPressurePa()).isCloseTo(3e5 - t.requiredOriginPressurePa(), within(1e-9));
        }
        Network.TerminalResult worst = r.terminals().stream()
                .max((a, b) -> Double.compare(a.requiredOriginPressurePa(), b.requiredOriginPressurePa()))
                .orElseThrow();
        assertThat(r.criticalTerminalId()).isEqualTo(worst.terminalId());
        assertThat(r.criticalRequiredOriginPressurePa()).isEqualTo(worst.requiredOriginPressurePa());
        assertThat(r.criticalResidualPressurePa()).isEqualTo(worst.residualPressurePa());
    }

    @Test
    void noOriginPressureMeansNoResidual() {
        Network.Result r = Network.calculate(new Network.Input(dwelling(PipeSize.of(22, 1)), Water.COLD, null,
                new Sizing.Criteria(1.5, null), PipeMaterial.COPPER.sizes(), null));
        assertThat(r.criticalResidualPressurePa()).isNull();
        assertThat(r.terminals()).allSatisfy(t -> assertThat(t.residualPressurePa()).isNull());
    }

    @Test
    void imposedCoefficientIsUsedOnEverySectionServingSeveralAppliances() {
        Network.Result r = Network.calculate(new Network.Input(dwelling(PipeSize.of(22, 1)), Water.COLD, Simultaneity.Rule.imposed(0.6),
                new Sizing.Criteria(1.5, null), PipeMaterial.COPPER.sizes(), null));
        assertThat(r.sections()).allSatisfy(n -> assertThat(n.flow().coefficient()).isEqualTo(0.6));
    }

    @Test
    void hotelFactorRaisesProbableFlowsSectionBySection() {
        Network.Result r = Network.calculate(new Network.Input(dwelling(PipeSize.of(22, 1)), Water.COLD,
                Simultaneity.Rule.factor(1.25), new Sizing.Criteria(1.5, null), PipeMaterial.COPPER.sizes(), null));
        Network.NodeResult col = r.sections().get(0);
        // x = 5 : y = 1 / racine(4) = 0,5 ; 0,82 x 0,5 = 0,41 l/s.
        assertThat(col.flow().coefficient()).isCloseTo(0.5, within(1e-12));
        assertThat(Units.m3sToLs(col.flow().probableFlowM3s())).isCloseTo(0.41, within(1e-12));
        Network.NodeResult cuis = r.sections().stream().filter(n -> n.id().equals("CUIS")).findFirst().orElseThrow();
        // x = 2 : y = 1.
        assertThat(cuis.flow().coefficient()).isCloseTo(1.0, within(1e-12));
    }

    @Test
    void invalidNetworksAreRejected() {
        PipeSize p = PipeSize.of(16, 1);
        List<ApplianceGroup> sink = List.of(ApplianceGroup.of(Appliance.KITCHEN_SINK, 1));
        Water w = Water.COLD;

        assertThatThrownBy(() -> Network.calculate(new Network.Input(List.of(), w, null, null, null, null)))
                .hasMessageContaining("au moins un troncon");
        assertThatThrownBy(() -> Network.calculate(new Network.Input(List.of(
                node("A", null, 1, 0, p, sink), node("B", null, 1, 0, p, sink)), w, null, null, null, null)))
                .hasMessageContaining("plusieurs troncons racines");
        assertThatThrownBy(() -> Network.calculate(new Network.Input(List.of(
                node("A", null, 1, 0, p, sink), node("B", "Z", 1, 0, p, sink)), w, null, null, null, null)))
                .hasMessageContaining("parent inconnu");
        assertThatThrownBy(() -> Network.calculate(new Network.Input(List.of(
                node("A", null, 1, 0, p, sink), node("B", "C", 1, 0, p, sink), node("C", "B", 1, 0, p, sink)),
                w, null, null, null, null)))
                .hasMessageContaining("cycle");
        assertThatThrownBy(() -> Network.calculate(new Network.Input(List.of(
                node("A", null, 1, 0, p, List.of())), w, null, null, null, null)))
                .hasMessageContaining("au moins un appareil");
        assertThatThrownBy(() -> Network.calculate(new Network.Input(List.of(
                node("A", null, 1, 0, null, sink)), w, null, null, null, null)))
                .hasMessageContaining("criteres de dimensionnement");
        assertThatThrownBy(() -> Network.calculate(new Network.Input(List.of(
                node("A", null, 1, 0, p, sink), node("A", "A", 1, 0, p, sink)), w, null, null, null, null)))
                .hasMessageContaining("en double");
    }
}
