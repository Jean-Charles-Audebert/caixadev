package dev.caixadev.tools.plbsanitaire.api;

import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.*;
import dev.caixadev.tools.ToolsOpenApiConfig;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

/**
 * API machine de l'outil {@code plb-sanitaire} v1 (ADR-0013), exposee sur
 * {@code https://api.caixadev.dev/plb-sanitaire/v1}. Authentification par cle
 * d'API ({@code Authorization: Bearer cxd_...}, portee {@code plb-sanitaire}).
 *
 * <p>Calculs sans etat : aucune donnee n'est conservee. La logique est dans
 * {@link PlbSanitaireService}, partagee avec le serveur MCP.
 */
@RestController
@RequestMapping("/plb-sanitaire/v1")
@Tag(name = "plb-sanitaire", description = "Canalisations d'eau froide et d'eau chaude sanitaire")
@SecurityRequirement(name = "apiKey")
public class PlbSanitaireController {

    private final PlbSanitaireService service;
    private final ToolsOpenApiConfig.Documents documents;

    public PlbSanitaireController(PlbSanitaireService service, ToolsOpenApiConfig.Documents documents) {
        this.service = service;
        this.documents = documents;
    }

    @PostMapping("/flows/probable")
    @Operation(summary = "Debit probable",
            description = "NF DTU 60.11 : Qp = y . somme des debits de base, y = 0,8 / racine(x - 1), "
                    + "ou y impose, ou facteur x formule du DTU (plafonne a 1).")
    public ProbableFlowResponse probableFlow(@Valid @RequestBody ProbableFlowRequest req) {
        return service.probableFlow(req);
    }

    @PostMapping("/sections/pressure-drop")
    @Operation(summary = "Perte de charge d'un troncon",
            description = "Vitesse, Reynolds, lambda (Colebrook-White), pertes lineique et singulieres.")
    public SectionResponse sectionPressureDrop(@Valid @RequestBody SectionRequest req) {
        return service.sectionPressureDrop(req);
    }

    @PostMapping("/sections/sizing")
    @Operation(summary = "Dimensionnement d'un tube",
            description = "Plus petit tube de la serie respectant la vitesse et la perte de charge lineique maximales.")
    public SizingResponse sizing(@Valid @RequestBody SizingRequest req) {
        return service.sizing(req);
    }

    @PostMapping("/networks/pressure-drop")
    @Operation(summary = "Calcul d'un reseau arborescent EF ou ECS",
            description = "Debits probables par troncon, dimensionnement des troncons sans tube, pression a fournir "
                    + "a l'origine et pression residuelle a chaque terminal, terminal le plus defavorise.")
    public NetworkResponse network(@Valid @RequestBody NetworkRequest req) {
        return service.network(req);
    }

    @GetMapping("/catalog")
    @Operation(summary = "Catalogue", description = "Appareils et debits de base, materiaux, series de tubes et "
            + "rugosites, types de raccords, temperature par defaut, statut de relecture des valeurs.")
    public CatalogResponse catalog() {
        return service.catalog();
    }

    @Hidden
    @GetMapping(value = "/openapi.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public byte[] openApi(HttpServletRequest request, Locale locale) throws Exception {
        return documents.json(request, ToolsOpenApiConfig.PLB_SANITAIRE, locale);
    }
}
