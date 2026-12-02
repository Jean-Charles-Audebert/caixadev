package dev.caixadev.tools.plbsanitaire.engine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class WaterAndFrictionTest {

    @Test
    void waterPropertiesMatchTableAndInterpolate() {
        assertThat(Water.COLD.density()).isCloseTo(999.70, within(1e-9));
        assertThat(Water.COLD.dynamicViscosity()).isCloseTo(1.306e-3, within(1e-12));
        // 55 degC : milieu de [50 ; 60].
        Water hot = new Water(55);
        assertThat(hot.density()).isCloseTo((988.03 + 983.20) / 2, within(1e-9));
        assertThat(hot.dynamicViscosity()).isCloseTo((0.5465e-3 + 0.4660e-3) / 2, within(1e-12));
        assertThat(new Water(100).density()).isCloseTo(958.35, within(1e-9));
        assertThat(Water.COLD.hydrostaticPressure(10)).isCloseTo(999.70 * 9.80665 * 10, within(1e-6));
    }

    @Test
    void waterOutsideLiquidRangeIsRejected() {
        assertThatThrownBy(() -> new Water(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Water(101)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void colebrookSolutionSatisfiesItsEquation() {
        double re = 1.4e4;
        double rel = 1e-4;
        double lambda = Friction.frictionFactor(re, rel * 0.014, 0.014);
        double residual = 1 / Math.sqrt(lambda) + 2 * Math.log10(rel / 3.7 + 2.51 / (re * Math.sqrt(lambda)));
        assertThat(residual).isCloseTo(0, within(1e-9));
        assertThat(Math.abs(lambda - Friction.haaland(re, rel)) / lambda).isLessThan(0.02);
    }

    @Test
    void laminarUsesHagenPoiseuille() {
        assertThat(Friction.frictionFactor(1000, 1e-6, 0.01)).isCloseTo(0.064, within(1e-12));
        assertThat(Friction.regime(1000)).isEqualTo(Friction.Regime.LAMINAR);
        assertThat(Friction.regime(3000)).isEqualTo(Friction.Regime.TRANSITIONAL);
        assertThat(Friction.regime(5000)).isEqualTo(Friction.Regime.TURBULENT);
    }

    @Test
    void copperSectionReferenceCase() {
        // Cuivre 16x1 (DI 14 mm), 0,2 l/s, eau a 10 degC, 10 m.
        PipeSize pipe = PipeMaterial.COPPER.size("16x1").orElseThrow();
        assertThat(pipe.innerDiameterM()).isCloseTo(0.014, within(1e-12));
        SectionResult r = new Section(Units.lsToM3s(0.2), 10, pipe, PipeMaterial.COPPER.roughnessM(),
                List.of(new Fitting.CustomZeta("Te", 1.5), new Fitting.FixedPressureDrop("Clapet", 5000)), 0.10)
                .calculate(Water.COLD);

        double v = 0.2e-3 / (Math.PI * 0.014 * 0.014 / 4);
        assertThat(r.velocityMs()).isCloseTo(v, within(1e-9));
        assertThat(r.velocityMs()).isCloseTo(1.2992, within(1e-4));
        assertThat(r.reynolds()).isCloseTo(v * 0.014 / (1.306e-3 / 999.70), within(1e-6));
        assertThat(r.regime()).isEqualTo(Friction.Regime.TURBULENT);
        double pd = 0.5 * 999.70 * v * v;
        assertThat(r.dynamicPressurePa()).isCloseTo(pd, within(1e-9));
        assertThat(r.linearPressureDropPaPerM()).isCloseTo(r.frictionFactor() / 0.014 * pd, within(1e-9));
        assertThat(r.linearPressureDropPaPerM()).isBetween(1600.0, 1900.0);
        assertThat(r.linearPressureDropPa()).isCloseTo(10 * r.linearPressureDropPaPerM(), within(1e-9));
        assertThat(r.allowancePressureDropPa()).isCloseTo(0.10 * r.linearPressureDropPa(), within(1e-9));
        assertThat(r.singularPressureDropPa())
                .isCloseTo(1.5 * pd + 5000 + r.allowancePressureDropPa(), within(1e-9));
        assertThat(r.totalPressureDropPa())
                .isCloseTo(r.linearPressureDropPa() + r.singularPressureDropPa(), within(1e-9));
        assertThat(r.fittings()).extracting(SectionResult.FittingResult::label).containsExactly("Te", "Clapet");
    }

    @Test
    void hotWaterLosesLessThanColdWater() {
        PipeSize pipe = PipeMaterial.PEX.size("16x1.5").orElseThrow();
        Section s = new Section(Units.lsToM3s(0.15), 1, pipe, PipeMaterial.PEX.roughnessM(), List.of(), 0);
        assertThat(s.calculate(new Water(60)).linearPressureDropPaPerM())
                .isLessThan(s.calculate(Water.COLD).linearPressureDropPaPerM());
    }

    @Test
    void pipeSizeDerivesInnerDiameter() {
        PipeSize pex = PipeSize.of(16, 1.5);
        assertThat(pex.designation()).isEqualTo("16x1.5");
        assertThat(pex.innerDiameterM()).isCloseTo(0.013, within(1e-12));
        PipeSize custom = PipeSize.inner(13.6);
        assertThat(custom.designation()).isEqualTo("DI 13.6");
        assertThat(Double.isNaN(custom.outerDiameterM())).isTrue();
        assertThatThrownBy(() -> PipeSize.of(10, 5)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void invalidSectionIsRejected() {
        PipeSize pipe = PipeSize.inner(14);
        assertThatThrownBy(() -> new Section(0, 1, pipe, 0, List.of(), 0)).hasMessageContaining("debit");
        assertThatThrownBy(() -> new Section(1e-4, -1, pipe, 0, List.of(), 0)).hasMessageContaining("longueur");
        assertThatThrownBy(() -> new Section(1e-4, 1, null, 0, List.of(), 0)).hasMessageContaining("tube");
        assertThatThrownBy(() -> new Fitting.CustomZeta("x", -1)).hasMessageContaining("zeta");
    }
}
