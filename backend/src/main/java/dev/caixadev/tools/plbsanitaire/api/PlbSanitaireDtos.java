package dev.caixadev.tools.plbsanitaire.api;

import dev.caixadev.tools.plbsanitaire.engine.Appliance;
import dev.caixadev.tools.plbsanitaire.engine.Friction;
import dev.caixadev.tools.plbsanitaire.engine.PipeMaterial;
import dev.caixadev.tools.plbsanitaire.engine.Sizing;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Contrat JSON de l'API {@code plb-sanitaire} v1 (ADR-0013).
 *
 * <p>Chaque champ porte son unite dans son nom ({@code flowLs},
 * {@code lengthM}, {@code innerDiameterMm}, {@code pressureDropPa},
 * {@code originPressureBar}) : un client (humain ou IA) n'a jamais a deviner
 * l'unite. Les bornes de taille limitent le cout d'un appel.
 */
public final class PlbSanitaireDtos {

    private PlbSanitaireDtos() {
    }

    static final String TEMPERATURE = "Temperature de l'eau, degC (0 a 100). Defaut : 10 (eau froide). "
            + "Pour l'ECS, saisir la temperature de distribution.";

    // ─── Entrees communes ────────────────────────────────────────────────────

    @Schema(description = """
            Appareil desservi. Soit type (tableau NF DTU 60.11, debit de base du catalogue), soit label et
            baseFlowLs (appareil hors tableau, debit fabricant ou CCTP). count : nombre d'appareils identiques.""")
    public record ApplianceDto(
            Appliance type,
            @Size(max = 100) String label,
            @Positive @Schema(description = "Debit de base d'un appareil, l/s", example = "0.2") Double baseFlowLs,
            @Min(1) @Max(10000) @Schema(description = "Nombre d'appareils (defaut 1)", example = "1") Integer count) {
    }

    @Schema(description = """
            Tube. Soit material et designation (serie du catalogue, ex. COPPER 16x1, PEX 16x1.5), soit
            innerDiameterMm (diametre interieur saisi). Rugosite : roughnessMm si fourni, sinon celle du materiau.""")
    public record PipeDto(
            PipeMaterial material,
            @Size(max = 20) @Schema(example = "16x1") String designation,
            @Positive @Schema(description = "Diametre interieur, mm") Double innerDiameterMm,
            @PositiveOrZero @Schema(description = "Rugosite absolue, mm") Double roughnessMm) {
    }

    public enum FittingType { CUSTOM_ZETA, FIXED_PRESSURE_DROP }

    @Schema(description = """
            Raccord ou organe porte par le troncon. CUSTOM_ZETA (label, zeta rapporte a la pression dynamique du
            troncon) ; FIXED_PRESSURE_DROP (label, pressureDropPa : donnee fabricant d'un compteur, clapet, filtre...
            au debit du troncon). Aucune table de zeta n'est fournie.""")
    public record FittingDto(
            @NotNull FittingType type,
            @NotBlank @Size(max = 100) String label,
            @PositiveOrZero Double zeta,
            @PositiveOrZero Double pressureDropPa) {
    }

    @Schema(description = "Criteres de dimensionnement. Aucune valeur par defaut : ils dependent du reseau et du local.")
    public record SizingCriteriaDto(
            @NotNull @Positive @Schema(description = "Vitesse maximale, m/s", example = "1.5") Double maxVelocityMs,
            @Positive @Schema(description = "Perte de charge lineique maximale, Pa/m (facultative)")
            Double maxPressureDropPaPerM) {
    }

    // ─── Debit probable ──────────────────────────────────────────────────────

    @Schema(description = "Debit probable d'un ensemble d'appareils (NF DTU 60.11 : Qp = y . somme qb, "
            + "y = 0,8 / racine(x - 1)), ou y impose, ou facteur x formule du DTU.")
    public record ProbableFlowRequest(
            @NotEmpty @Size(max = 200) List<@Valid @NotNull ApplianceDto> appliances,
            @DecimalMin(value = "0", inclusive = false) @DecimalMax("1")
            @Schema(description = "Coefficient de simultaneite impose, unique (exclusif de coefficientFactor)")
            Double imposedCoefficient,
            @DecimalMin(value = "0", inclusive = false) @DecimalMax("10")
            @Schema(description = "Facteur applique a la formule du DTU troncon par troncon, y plafonne a 1 "
                    + "(ex. hotel : 1.25, soit y = 1 / racine(x - 1)) ; exclusif de imposedCoefficient",
                    example = "1.25")
            Double coefficientFactor) {
    }

    public record ProbableFlowResponse(
            int applianceCount,
            double baseFlowSumLs,
            double coefficient,
            boolean coefficientImposed,
            double coefficientFactor,
            double probableFlowLs,
            String source) {
    }

    // ─── Troncon ─────────────────────────────────────────────────────────────

    @Schema(description = "Troncon a debit constant : Darcy-Weisbach, Colebrook-White.")
    public record SectionRequest(
            @NotNull @Positive @Schema(description = "Debit, l/s", example = "0.3") Double flowLs,
            @NotNull @PositiveOrZero @Schema(example = "10") Double lengthM,
            @NotNull @Valid PipeDto pipe,
            @Schema(description = TEMPERATURE) Double temperatureC,
            @Size(max = 50) List<@Valid @NotNull FittingDto> fittings,
            @PositiveOrZero @Max(200)
            @Schema(description = "Majoration forfaitaire des pertes singulieres, % de la perte lineique")
            Double singularAllowancePercent) {
    }

    public record FittingResultDto(String label, double pressureDropPa) {
    }

    public record SectionResponse(
            String designation,
            double innerDiameterMm,
            double velocityMs,
            double dynamicPressurePa,
            double reynolds,
            Friction.Regime regime,
            double frictionFactor,
            double linearPressureDropPaPerM,
            double linearPressureDropPa,
            double allowancePressureDropPa,
            double singularPressureDropPa,
            double totalPressureDropPa,
            List<FittingResultDto> fittings) {
    }

    // ─── Dimensionnement ─────────────────────────────────────────────────────

    @Schema(description = "Plus petit tube de la serie respectant les criteres. Serie : innerDiametersMm si fournie, "
            + "sinon celle du materiau.")
    public record SizingRequest(
            @NotNull @Positive @Schema(description = "Debit, l/s", example = "0.3") Double flowLs,
            PipeMaterial material,
            @Size(max = 50) List<@NotNull @Positive Double> innerDiametersMm,
            @PositiveOrZero @Schema(description = "Rugosite absolue, mm (sinon celle du materiau)") Double roughnessMm,
            @Schema(description = TEMPERATURE) Double temperatureC,
            @NotNull @Valid SizingCriteriaDto criteria) {
    }

    public record SizingResponse(
            String designation,
            double innerDiameterMm,
            double velocityMs,
            double linearPressureDropPaPerM,
            Sizing.LimitedBy limitedBy) {
    }

    // ─── Reseau ──────────────────────────────────────────────────────────────

    @Schema(description = """
            Troncon du reseau. parentId absent pour la racine (origine). appliances : appareils desservis en bout de
            troncon (obligatoires sur un terminal). pipe absent : tube dimensionne selon sizing et material du reseau.
            elevationChangeM : altitude de fin moins altitude de debut (positif en montee).""")
    public record NetworkSectionDto(
            @NotBlank @Size(max = 64) String id,
            @Size(max = 64) String parentId,
            @NotNull @PositiveOrZero Double lengthM,
            @Schema(description = "Denivele, m (fin - debut)", example = "3") Double elevationChangeM,
            @Valid PipeDto pipe,
            @Size(max = 50) List<@Valid @NotNull FittingDto> fittings,
            @PositiveOrZero @Max(200) Double singularAllowancePercent,
            @Size(max = 100) List<@Valid @NotNull ApplianceDto> appliances) {
    }

    @Schema(description = """
            Reseau arborescent EF ou ECS (sans bouclage). Debit de chaque troncon = debit probable des appareils en
            aval. material : serie de dimensionnement et rugosite des troncons sans tube.""")
    public record NetworkRequest(
            @NotEmpty @Size(max = 500) List<@Valid @NotNull NetworkSectionDto> sections,
            @Schema(description = TEMPERATURE) Double temperatureC,
            @DecimalMin(value = "0", inclusive = false) @DecimalMax("1")
            @Schema(description = "Coefficient de simultaneite impose, unique (exclusif de coefficientFactor)")
            Double imposedCoefficient,
            @DecimalMin(value = "0", inclusive = false) @DecimalMax("10")
            @Schema(description = "Facteur applique a la formule du DTU troncon par troncon, y plafonne a 1 "
                    + "(ex. hotel : 1.25, soit y = 1 / racine(x - 1)) ; exclusif de imposedCoefficient",
                    example = "1.25")
            Double coefficientFactor,
            PipeMaterial material,
            @PositiveOrZero @Schema(description = "Rugosite absolue, mm (sinon celle du materiau)") Double roughnessMm,
            @Valid SizingCriteriaDto sizing,
            @PositiveOrZero @Schema(description = "Pression disponible a l'origine, bar (relative)", example = "3")
            Double originPressureBar) {
    }

    public record NetworkSectionResultDto(
            String id,
            String parentId,
            int applianceCount,
            double baseFlowSumLs,
            double coefficient,
            double probableFlowLs,
            boolean sized,
            Sizing.LimitedBy limitedBy,
            SectionResponse hydraulics,
            double hydrostaticPressurePa,
            double requiredOriginPressureBar,
            Double residualPressureBar) {
    }

    public record TerminalResultDto(
            String terminalId,
            List<String> path,
            double pressureDropPa,
            double hydrostaticPressurePa,
            double requiredOriginPressureBar,
            Double residualPressureBar) {
    }

    public record NetworkResponse(
            ProbableFlowResponse totalFlow,
            String criticalTerminalId,
            double criticalRequiredOriginPressureBar,
            Double criticalResidualPressureBar,
            List<NetworkSectionResultDto> sections,
            List<TerminalResultDto> terminals) {
    }

    // ─── Catalogue ───────────────────────────────────────────────────────────

    public record ApplianceCatalogDto(Appliance type, String label, double baseFlowLs) {
    }

    public record PipeSizeDto(String designation, double outerDiameterMm, double innerDiameterMm) {
    }

    public record MaterialDto(PipeMaterial material, String label, double roughnessMm, String sizeSource,
                              List<PipeSizeDto> sizes) {
    }

    public record CatalogResponse(
            List<ApplianceCatalogDto> appliances,
            String applianceSource,
            String simultaneitySource,
            List<MaterialDto> materials,
            List<FittingType> fittingTypes,
            double defaultTemperatureC,
            String reviewStatus) {
    }
}
