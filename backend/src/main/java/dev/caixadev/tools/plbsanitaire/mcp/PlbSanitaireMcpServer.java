package dev.caixadev.tools.plbsanitaire.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.caixadev.tools.mcp.McpToolFactory;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.NetworkRequest;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.ProbableFlowRequest;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.SectionRequest;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireDtos.SizingRequest;
import dev.caixadev.tools.plbsanitaire.api.PlbSanitaireService;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpStatelessSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStatelessServerTransport;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Serveur MCP de {@code plb-sanitaire} (ADR-0013), expose publiquement sur
 * {@code https://mcp.caixadev.dev/plb-sanitaire} (Traefik reecrit le chemin en
 * {@value #ENDPOINT}).
 *
 * <p>Meme construction que le serveur {@code cvc-gaines} : transport HTTP sans
 * etat, cle d'API (portee {@code plb-sanitaire}) verifiee par la chaine de
 * securite des outils, memes cas d'usage et memes DTO que l'API REST
 * ({@link PlbSanitaireService}).
 */
@Configuration
public class PlbSanitaireMcpServer {

    static final String ENDPOINT = "/plb-sanitaire/mcp";
    private static final int MAX_REQUEST_BYTES = 512 * 1024;

    private static final String INSTRUCTIONS = """
            Calculs de canalisations d'eau froide (EF) et d'eau chaude sanitaire (ECS), sans bouclage. Unites dans \
            chaque nom de champ : debits en l/s (flowLs, baseFlowLs), longueurs en m, diametres en mm, pertes de \
            charge en Pa et Pa/m, pressions d'origine et residuelles en bar, temperatures en degC (defaut 10 degC ; \
            saisir la temperature de distribution pour l'ECS). Debit probable selon NF DTU 60.11 \
            (y = 0,8 / racine(x - 1)), ou coefficient impose (imposedCoefficient), ou facteur applique a la formule \
            troncon par troncon (coefficientFactor, ex. hotel 1.25 soit y = 1 / racine(x - 1), plafonne a 1). \
            Aucune vitesse maximale par defaut : la fournir pour \
            dimensionner. Appeler plb_sanitaire_catalog pour les appareils, materiaux et series de tubes. Les valeurs \
            tabulees sont a relire par le porteur (champ reviewStatus du catalogue) : le signaler dans tout resultat \
            remis a un tiers.""";

    @Bean
    public HttpServletStatelessServerTransport plbSanitaireMcpTransport(ObjectMapper objectMapper) {
        return HttpServletStatelessServerTransport.builder()
                .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
                .messageEndpoint(ENDPOINT)
                .maxRequestSize(MAX_REQUEST_BYTES)
                .build();
    }

    @Bean
    public ServletRegistrationBean<HttpServletStatelessServerTransport> plbSanitaireMcpServlet(
            @Qualifier("plbSanitaireMcpTransport") HttpServletStatelessServerTransport transport) {
        ServletRegistrationBean<HttpServletStatelessServerTransport> registration =
                new ServletRegistrationBean<>(transport, ENDPOINT);
        registration.setName("plb-sanitaire-mcp");
        return registration;
    }

    @Bean(destroyMethod = "close")
    public McpStatelessSyncServer plbSanitaireMcp(
            @Qualifier("plbSanitaireMcpTransport") HttpServletStatelessServerTransport transport,
            ObjectMapper objectMapper, Validator validator, PlbSanitaireService service) {
        McpJsonMapper jsonMapper = new JacksonMcpJsonMapper(objectMapper);
        McpToolFactory tools = new McpToolFactory(objectMapper, validator);

        return McpServer.sync(transport)
                .serverInfo("plb-sanitaire", "1.0.0")
                .instructions(INSTRUCTIONS)
                .jsonMapper(jsonMapper)
                .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
                // Validation par les contraintes Jakarta des DTO (messages en francais).
                .validateToolInputs(false)
                .tools(
                        tools.readOnly("plb_sanitaire_probable_flow", "Debit probable",
                                "Debit probable d'un ensemble d'appareils sanitaires (NF DTU 60.11) : somme des debits "
                                        + "de base, coefficient de simultaneite y = 0,8 / racine(x - 1), impose, ou majore par un "
                                        + "facteur (hotel : 1.25).",
                                ProbableFlowRequest.class, service::probableFlow),
                        tools.readOnly("plb_sanitaire_section_pressure_drop", "Perte de charge d'un troncon",
                                "Perte de charge d'un troncon d'eau a debit constant : vitesse, Reynolds, coefficient "
                                        + "de Darcy (Colebrook-White), pertes lineique et singulieres, eau a la "
                                        + "temperature donnee.",
                                SectionRequest.class, service::sectionPressureDrop),
                        tools.readOnly("plb_sanitaire_pipe_sizing", "Dimensionnement d'un tube",
                                "Plus petit tube d'une serie (cuivre, PER, multicouche ou diametres saisis) "
                                        + "respectant la vitesse maximale et, si fournie, la perte de charge lineique "
                                        + "maximale.",
                                SizingRequest.class, service::sizing),
                        tools.readOnly("plb_sanitaire_network_pressure_drop", "Calcul d'un reseau EF ou ECS",
                                "Reseau arborescent : debit probable de chaque troncon d'apres les appareils en aval, "
                                        + "dimensionnement des troncons sans tube, pression a fournir a l'origine et "
                                        + "pression residuelle a chaque terminal (denivele compris), terminal le plus "
                                        + "defavorise.",
                                NetworkRequest.class, service::network),
                        tools.readOnly("plb_sanitaire_catalog", "Catalogue",
                                "Appareils et debits de base (NF DTU 60.11), materiaux, series de tubes et "
                                        + "rugosites, types de raccords, temperature par defaut, statut de relecture.",
                                McpToolFactory.Empty.class, empty -> service.catalog()))
                .build();
    }
}
