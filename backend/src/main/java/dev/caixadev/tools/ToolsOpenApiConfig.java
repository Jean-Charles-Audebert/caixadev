package dev.caixadev.tools;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import jakarta.servlet.http.HttpServletRequest;
import org.springdoc.core.models.GroupedOpenApi;
import org.springdoc.webmvc.api.MultipleOpenApiWebMvcResource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Locale;

/**
 * Contrats OpenAPI des outils de calcul (ADR-0010, ADR-0013) : un groupe
 * springdoc par outil, limite a ses routes.
 *
 * <p>Les documents internes de springdoc ({@code /tools-openapi/<groupe>})
 * sont refuses par la chaine de securite « cookie » et ne sont pas routes par
 * Traefik. Chaque outil sert son propre contrat sous son prefixe
 * ({@code /<outil>/v1/openapi.json}) : il est donc protege par la portee de
 * cet outil, et une cle d'un outil ne lit pas le contrat d'un autre.
 */
@Configuration
public class ToolsOpenApiConfig {

    public static final String CVC_GAINES = "cvc-gaines";
    public static final String PLB_SANITAIRE = "plb-sanitaire";

    private static final String SERVER = "https://api.caixadev.dev";

    @Bean
    public GroupedOpenApi cvcGainesOpenApi() {
        return group(CVC_GAINES, "dev.caixadev.tools.cvcgaines.api",
                "Calculs aerauliques : pertes de charge (Darcy-Weisbach, Colebrook-White), "
                        + "reseaux arborescents et chemin critique, dimensionnement sur series normalisees, "
                        + "debits reglementaires (arrete du 24 mars 1982, Code du travail R4222-6). "
                        + "Unite dans chaque nom de champ.");
    }

    @Bean
    public GroupedOpenApi plbSanitaireOpenApi() {
        return group(PLB_SANITAIRE, "dev.caixadev.tools.plbsanitaire.api",
                "Canalisations d'eau froide et d'eau chaude sanitaire (sans bouclage) : debits de base et debit "
                        + "probable (NF DTU 60.11), pertes de charge (Darcy-Weisbach, Colebrook-White, eau selon la "
                        + "temperature), dimensionnement sur series cuivre, PER et multicouche, reseaux arborescents "
                        + "et pression residuelle. Unite dans chaque nom de champ. Valeurs tabulees a relire "
                        + "(ADR-0013).");
    }

    private static GroupedOpenApi group(String tool, String apiPackage, String description) {
        return GroupedOpenApi.builder()
                .group(tool)
                .pathsToMatch("/" + tool + "/v1/**")
                .packagesToScan(apiPackage)
                .addOpenApiCustomizer(openApi -> openApi
                        .info(new Info().title(tool).version("v1").description(description))
                        .servers(List.of(new Server().url(SERVER)))
                        .components((openApi.getComponents() == null ? new Components() : openApi.getComponents())
                                .addSecuritySchemes("apiKey", new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .description("Cle d'API cxd_... (portee " + tool
                                                + "), creee par le superadmin."))))
                .build();
    }

    /** Acces aux documents des groupes, pour les servir sous le prefixe de chaque outil. */
    @Bean
    public Documents toolsOpenApiDocuments(ObjectProvider<MultipleOpenApiWebMvcResource> resource,
                                           @Value("${springdoc.api-docs.path}") String apiDocsPath) {
        return new Documents(resource, apiDocsPath);
    }

    public record Documents(ObjectProvider<MultipleOpenApiWebMvcResource> resource, String apiDocsPath) {

        public byte[] json(HttpServletRequest request, String group, Locale locale) throws Exception {
            return resource.getObject().openapiJson(request, apiDocsPath, group, locale);
        }
    }
}
