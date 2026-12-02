package dev.caixadev.tools.plbsanitaire.api;

import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.*;
import dev.caixadev.tools.plbsanitaire.engine.Appliance;
import dev.caixadev.tools.plbsanitaire.engine.Network;
import dev.caixadev.tools.plbsanitaire.engine.PipeMaterial;
import dev.caixadev.tools.plbsanitaire.engine.PipeSize;
import dev.caixadev.tools.plbsanitaire.engine.Section;
import dev.caixadev.tools.plbsanitaire.engine.Simultaneity;
import dev.caixadev.tools.plbsanitaire.engine.Sizing;
import dev.caixadev.tools.plbsanitaire.engine.Units;
import dev.caixadev.tools.plbsanitaire.engine.Water;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

import static dev.caixadev.tools.plbsanitaire.api.PlbSanitaireMapper.bar;
import static dev.caixadev.tools.plbsanitaire.api.PlbSanitaireMapper.round;

/**
 * Cas d'usage de {@code plb-sanitaire}, partages par l'API REST
 * ({@link PlbSanitaireController}) et le serveur MCP
 * ({@code dev.caixadev.tools.plbsanitaire.mcp}). Les entrees sont supposees
 * deja validees (Bean Validation) ; une incoherence detectee leve
 * {@link IllegalArgumentException}.
 */
@Service
public class PlbSanitaireService {

    static final String REVIEW_STATUS = "Valeurs tabulees (debits de base, coefficient de simultaneite, series de "
            + "tubes, rugosites, proprietes de l'eau) a relire par le porteur contre les normes citees (ADR-0013).";

    public ProbableFlowResponse probableFlow(ProbableFlowRequest req) {
        return PlbSanitaireMapper.flow(Simultaneity.probableFlow(PlbSanitaireMapper.appliances(req.appliances()),
                PlbSanitaireMapper.rule(req.imposedCoefficient(), req.coefficientFactor())));
    }

    public SectionResponse sectionPressureDrop(SectionRequest req) {
        PlbSanitaireMapper.ResolvedPipe pipe = PlbSanitaireMapper.pipe(req.pipe(), null);
        Section section = new Section(Units.lsToM3s(req.flowLs()), req.lengthM(), pipe.pipe(), pipe.roughnessM(),
                PlbSanitaireMapper.fittings(req.fittings()), PlbSanitaireMapper.allowance(req.singularAllowancePercent()));
        return PlbSanitaireMapper.section(section.calculate(PlbSanitaireMapper.water(req.temperatureC())), pipe.pipe());
    }

    public SizingResponse sizing(SizingRequest req) {
        List<PipeSize> series = series(req.material(), req.innerDiametersMm());
        Double roughnessMm = PlbSanitaireMapper.roughnessMm(req.material(), req.roughnessMm());
        if (roughnessMm == null) {
            throw new IllegalArgumentException("rugosite inconnue : saisir material ou roughnessMm");
        }
        Sizing.Result r = Sizing.size(Units.lsToM3s(req.flowLs()), series, Units.mmToM(roughnessMm),
                PlbSanitaireMapper.criteria(req.criteria()), PlbSanitaireMapper.water(req.temperatureC()));
        return new SizingResponse(r.pipe().designation(), round(Units.mToMm(r.pipe().innerDiameterM()), 3),
                round(r.velocityMs(), 3), round(r.pressureDropPaPerM(), 3), r.limitedBy());
    }

    public NetworkResponse network(NetworkRequest req) {
        Double networkRoughnessMm = PlbSanitaireMapper.roughnessMm(req.material(), req.roughnessMm());
        List<Network.Node> nodes = req.sections().stream().map(s -> {
            PipeSize pipe = null;
            Double roughnessMm = networkRoughnessMm;
            if (s.pipe() != null) {
                PlbSanitaireMapper.ResolvedPipe resolved = PlbSanitaireMapper.pipe(s.pipe(), networkRoughnessMm);
                pipe = resolved.pipe();
                roughnessMm = Units.mToMm(resolved.roughnessM());
            } else if (roughnessMm == null) {
                throw new IllegalArgumentException("troncon " + s.id() + " : sans tube, il faut material (ou "
                        + "roughnessMm) au niveau du reseau pour le dimensionner");
            }
            return new Network.Node(s.id(), s.parentId(), s.lengthM(),
                    s.elevationChangeM() == null ? 0 : s.elevationChangeM(), pipe, Units.mmToM(roughnessMm),
                    PlbSanitaireMapper.fittings(s.fittings()),
                    PlbSanitaireMapper.allowance(s.singularAllowancePercent()),
                    PlbSanitaireMapper.appliances(s.appliances()));
        }).toList();

        boolean needsSizing = nodes.stream().anyMatch(n -> n.pipe() == null);
        if (needsSizing && req.material() == null) {
            throw new IllegalArgumentException("des troncons sont a dimensionner : saisir material (serie de tubes)");
        }
        Network.Result r = Network.calculate(new Network.Input(nodes, PlbSanitaireMapper.water(req.temperatureC()),
                PlbSanitaireMapper.rule(req.imposedCoefficient(), req.coefficientFactor()),
                PlbSanitaireMapper.criteria(req.sizing()),
                req.material() == null ? null : req.material().sizes(),
                req.originPressureBar() == null ? null : Units.barToPa(req.originPressureBar())));

        List<NetworkSectionResultDto> sections = r.sections().stream()
                .map(n -> new NetworkSectionResultDto(n.id(), n.parentId(), n.flow().applianceCount(),
                        round(Units.m3sToLs(n.flow().baseFlowSumM3s()), 4), round(n.flow().coefficient(), 4),
                        round(Units.m3sToLs(n.flow().probableFlowM3s()), 4), n.sizing() != null,
                        n.sizing() == null ? null : n.sizing().limitedBy(),
                        PlbSanitaireMapper.section(n.section(), n.pipe()), round(n.hydrostaticPressurePa(), 3),
                        bar(n.requiredOriginPressurePa()), bar(n.residualPressurePa())))
                .toList();
        List<TerminalResultDto> terminals = r.terminals().stream()
                .map(t -> new TerminalResultDto(t.terminalId(), t.path(), round(t.pressureDropPa(), 3),
                        round(t.hydrostaticPressurePa(), 3), bar(t.requiredOriginPressurePa()),
                        bar(t.residualPressurePa())))
                .toList();
        return new NetworkResponse(PlbSanitaireMapper.flow(r.totalFlow()), r.criticalTerminalId(),
                bar(r.criticalRequiredOriginPressurePa()), bar(r.criticalResidualPressurePa()), sections, terminals);
    }

    public CatalogResponse catalog() {
        return new CatalogResponse(
                Arrays.stream(Appliance.values())
                        .map(a -> new ApplianceCatalogDto(a, a.label(), a.baseFlowLs()))
                        .toList(),
                Appliance.SOURCE,
                Simultaneity.SOURCE,
                Arrays.stream(PipeMaterial.values())
                        .map(m -> new MaterialDto(m, m.label(), round(Units.mToMm(m.roughnessM()), 4), m.sizeSource(),
                                m.sizes().stream()
                                        .map(s -> new PipeSizeDto(s.designation(), round(Units.mToMm(s.outerDiameterM()), 3),
                                                round(Units.mToMm(s.innerDiameterM()), 3)))
                                        .toList()))
                        .toList(),
                List.of(FittingType.values()),
                Water.COLD.temperatureC(),
                REVIEW_STATUS);
    }

    private static List<PipeSize> series(PipeMaterial material, List<Double> innerDiametersMm) {
        if (innerDiametersMm != null && !innerDiametersMm.isEmpty()) {
            return innerDiametersMm.stream().map(PipeSize::inner).toList();
        }
        if (material == null) {
            throw new IllegalArgumentException("serie de tubes : saisir material ou innerDiametersMm");
        }
        return material.sizes();
    }
}
