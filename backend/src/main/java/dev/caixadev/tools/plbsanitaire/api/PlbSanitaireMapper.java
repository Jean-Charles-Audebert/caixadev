package dev.caixadev.tools.plbsanitaire.api;

import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.ApplianceDto;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.FittingDto;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.FittingResultDto;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.PipeDto;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.ProbableFlowResponse;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.SectionResponse;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.SizingCriteriaDto;
import dev.caixadev.tools.plbsanitaire.engine.ApplianceGroup;
import dev.caixadev.tools.plbsanitaire.engine.Fitting;
import dev.caixadev.tools.plbsanitaire.engine.PipeMaterial;
import dev.caixadev.tools.plbsanitaire.engine.PipeSize;
import dev.caixadev.tools.plbsanitaire.engine.SectionResult;
import dev.caixadev.tools.plbsanitaire.engine.Simultaneity;
import dev.caixadev.tools.plbsanitaire.engine.Sizing;
import dev.caixadev.tools.plbsanitaire.engine.Units;
import dev.caixadev.tools.plbsanitaire.engine.Water;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Traduction DTO &lt;-&gt; moteur (unites d'usage &lt;-&gt; SI). Aucune formule ici :
 * seulement les choix de saisie (catalogue ou valeur libre) et les arrondis
 * d'affichage. Une saisie incoherente leve {@link IllegalArgumentException}
 * (rendue en 400 par l'API, en erreur d'outil par le serveur MCP).
 */
final class PlbSanitaireMapper {

    private PlbSanitaireMapper() {
    }

    /** Tube resolu et sa rugosite, m. */
    record ResolvedPipe(PipeSize pipe, double roughnessM) {
    }

    static Water water(Double temperatureC) {
        return temperatureC == null ? Water.COLD : new Water(temperatureC);
    }

    static ApplianceGroup appliance(ApplianceDto dto) {
        int count = dto.count() == null ? 1 : dto.count();
        if (dto.type() != null) {
            if (dto.baseFlowLs() != null) {
                throw new IllegalArgumentException("appareil " + dto.type()
                        + " : debit de base du catalogue, ne pas saisir baseFlowLs (ou retirer type)");
            }
            return ApplianceGroup.of(dto.type(), count);
        }
        if (dto.label() == null || dto.label().isBlank() || dto.baseFlowLs() == null) {
            throw new IllegalArgumentException("appareil : saisir type, ou label et baseFlowLs");
        }
        return ApplianceGroup.custom(dto.label(), Units.lsToM3s(dto.baseFlowLs()), count);
    }

    static List<ApplianceGroup> appliances(List<ApplianceDto> dtos) {
        return dtos == null ? List.of() : dtos.stream().map(PlbSanitaireMapper::appliance).toList();
    }

    /**
     * @param fallbackRoughnessMm rugosite a defaut de celle du tube ou de son materiau (reseau), ou {@code null}
     */
    static ResolvedPipe pipe(PipeDto dto, Double fallbackRoughnessMm) {
        PipeSize size;
        if (dto.innerDiameterMm() != null) {
            if (dto.designation() != null) {
                throw new IllegalArgumentException("tube : saisir designation (catalogue) ou innerDiameterMm, pas les deux");
            }
            size = PipeSize.inner(dto.innerDiameterMm());
        } else {
            if (dto.material() == null || dto.designation() == null) {
                throw new IllegalArgumentException("tube : saisir material et designation, ou innerDiameterMm");
            }
            size = dto.material().size(dto.designation()).orElseThrow(() -> new IllegalArgumentException(
                    "tube " + dto.material() + " : designation inconnue " + dto.designation() + " (disponibles : "
                            + dto.material().sizes().stream().map(PipeSize::designation)
                            .collect(Collectors.joining(", ")) + ")"));
        }
        Double roughnessMm = dto.roughnessMm() != null ? dto.roughnessMm()
                : dto.material() != null ? Units.mToMm(dto.material().roughnessM())
                : fallbackRoughnessMm;
        if (roughnessMm == null) {
            throw new IllegalArgumentException("tube " + size.designation() + " : rugosite inconnue, saisir material "
                    + "ou roughnessMm");
        }
        return new ResolvedPipe(size, Units.mmToM(roughnessMm));
    }

    /** Rugosite par defaut d'un ensemble (requete de dimensionnement ou reseau), mm, ou {@code null}. */
    static Double roughnessMm(PipeMaterial material, Double roughnessMm) {
        if (roughnessMm != null) {
            return roughnessMm;
        }
        return material == null ? null : Units.mToMm(material.roughnessM());
    }

    static List<Fitting> fittings(List<FittingDto> dtos) {
        if (dtos == null) {
            return List.of();
        }
        return dtos.stream().map(f -> switch (f.type()) {
            case CUSTOM_ZETA -> {
                if (f.zeta() == null) {
                    throw new IllegalArgumentException("raccord " + f.label() + " : zeta obligatoire");
                }
                yield (Fitting) new Fitting.CustomZeta(f.label(), f.zeta());
            }
            case FIXED_PRESSURE_DROP -> {
                if (f.pressureDropPa() == null) {
                    throw new IllegalArgumentException("organe " + f.label() + " : pressureDropPa obligatoire");
                }
                yield new Fitting.FixedPressureDrop(f.label(), f.pressureDropPa());
            }
        }).toList();
    }

    static double allowance(Double percent) {
        return percent == null ? 0 : percent / 100.0;
    }

    static Sizing.Criteria criteria(SizingCriteriaDto dto) {
        return dto == null ? null : new Sizing.Criteria(dto.maxVelocityMs(), dto.maxPressureDropPaPerM());
    }

    static Simultaneity.Rule rule(Double imposedCoefficient, Double coefficientFactor) {
        return new Simultaneity.Rule(imposedCoefficient, coefficientFactor);
    }

    static ProbableFlowResponse flow(Simultaneity.Result r) {
        return new ProbableFlowResponse(r.applianceCount(), round(Units.m3sToLs(r.baseFlowSumM3s()), 4),
                round(r.coefficient(), 4), r.imposed(), r.factor(), round(Units.m3sToLs(r.probableFlowM3s()), 4),
                Simultaneity.SOURCE);
    }

    static SectionResponse section(SectionResult r, PipeSize pipe) {
        return new SectionResponse(pipe.designation(), round(Units.mToMm(pipe.innerDiameterM()), 3),
                round(r.velocityMs(), 3), round(r.dynamicPressurePa(), 3), Math.round(r.reynolds()), r.regime(),
                round(r.frictionFactor(), 5), round(r.linearPressureDropPaPerM(), 3),
                round(r.linearPressureDropPa(), 3), round(r.allowancePressureDropPa(), 3),
                round(r.singularPressureDropPa(), 3), round(r.totalPressureDropPa(), 3),
                r.fittings().stream().map(f -> new FittingResultDto(f.label(), round(f.pressureDropPa(), 3))).toList());
    }

    static double bar(double pa) {
        return round(Units.paToBar(pa), 4);
    }

    static Double bar(Double pa) {
        return pa == null ? null : bar(pa.doubleValue());
    }

    static double round(double value, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }
}
