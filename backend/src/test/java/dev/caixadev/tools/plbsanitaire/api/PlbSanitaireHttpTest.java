package dev.caixadev.tools.plbsanitaire.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.caixadev.domain.model.ApiKey;
import dev.caixadev.domain.model.ApiKeySecret;
import dev.caixadev.domain.port.out.ApiKeyRepository;
import dev.caixadev.home.HomeApplication;
import dev.caixadev.infrastructure.persistence.repository.ApiKeyJpaRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** Tests HTTP de l'API plb-sanitaire v1, avec une vraie cle d'API. */
@SpringBootTest(classes = HomeApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class PlbSanitaireHttpTest {

    private static final String BASE = "/plb-sanitaire/v1";

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private ApiKeyRepository apiKeyRepository;

    @Autowired
    private ApiKeyJpaRepository apiKeyJpaRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private final List<UUID> keys = new ArrayList<>();
    private String rawKey;

    @BeforeEach
    void createKey() {
        rawKey = key("plb-sanitaire");
    }

    @AfterEach
    void deleteKeys() {
        keys.forEach(apiKeyJpaRepository::deleteById);
        keys.clear();
    }

    private String key(String scope) {
        ApiKeySecret.Generated g = ApiKeySecret.generate();
        ApiKey saved = apiKeyRepository.save(new ApiKey(UUID.randomUUID(), "plb-sanitaire-test", g.keyPrefix(),
                ApiKeySecret.hash(g.rawKey()), List.of(scope), "test@example.test", Instant.now(), null, null, null));
        keys.add(saved.id());
        return g.rawKey();
    }

    @Test
    void probableFlowFollowsDtu6011() throws Exception {
        JsonNode r = post("/flows/probable", """
                {"appliances": [{"type": "KITCHEN_SINK"}, {"type": "WASHBASIN"}, {"type": "SHOWER"},
                                {"type": "WC_CISTERN"}, {"label": "Lave-linge fabricant", "baseFlowLs": 0.2}]}
                """, 200);
        assertThat(r.get("applianceCount").asInt()).isEqualTo(5);
        assertThat(r.get("baseFlowSumLs").asDouble()).isCloseTo(0.92, within(1e-9));
        assertThat(r.get("coefficient").asDouble()).isCloseTo(0.4, within(1e-9));
        assertThat(r.get("probableFlowLs").asDouble()).isCloseTo(0.368, within(1e-9));
        assertThat(r.get("coefficientImposed").asBoolean()).isFalse();
        assertThat(r.get("source").asText()).contains("DTU 60.11");
    }

    @Test
    void sectionPressureDropReproducesEngineCase() throws Exception {
        JsonNode r = post("/sections/pressure-drop", """
                {"flowLs": 0.2, "lengthM": 10, "pipe": {"material": "COPPER", "designation": "16x1"},
                 "fittings": [{"type": "CUSTOM_ZETA", "label": "Te", "zeta": 1.5},
                              {"type": "FIXED_PRESSURE_DROP", "label": "Clapet", "pressureDropPa": 5000}],
                 "singularAllowancePercent": 10}
                """, 200);
        assertThat(r.get("designation").asText()).isEqualTo("16x1");
        assertThat(r.get("innerDiameterMm").asDouble()).isEqualTo(14.0);
        assertThat(r.get("velocityMs").asDouble()).isCloseTo(1.299, within(0.001));
        assertThat(r.get("regime").asText()).isEqualTo("TURBULENT");
        assertThat(r.get("linearPressureDropPaPerM").asDouble()).isBetween(1600.0, 1900.0);
        double pd = r.get("dynamicPressurePa").asDouble();
        assertThat(r.get("singularPressureDropPa").asDouble())
                .isCloseTo(1.5 * pd + 5000 + r.get("allowancePressureDropPa").asDouble(), within(0.01));
        assertThat(r.get("fittings")).hasSize(2);
    }

    @Test
    void sizingAndNetwork() throws Exception {
        JsonNode sized = post("/sections/sizing", """
                {"flowLs": 0.368, "material": "COPPER", "criteria": {"maxVelocityMs": 1.5}}
                """, 200);
        assertThat(sized.get("designation").asText()).isEqualTo("22x1");
        assertThat(sized.get("limitedBy").asText()).isEqualTo("VELOCITY");

        JsonNode net = post("/networks/pressure-drop", """
                {"material": "PEX", "sizing": {"maxVelocityMs": 2.0}, "originPressureBar": 3, "temperatureC": 55,
                 "sections": [
                   {"id": "COL", "lengthM": 5, "elevationChangeM": 3,
                    "pipe": {"material": "MULTILAYER", "designation": "26x3"}},
                   {"id": "CUIS", "parentId": "COL", "lengthM": 4,
                    "appliances": [{"type": "KITCHEN_SINK"}, {"type": "DISHWASHER"}]},
                   {"id": "SDE", "parentId": "COL", "lengthM": 8, "elevationChangeM": 1, "singularAllowancePercent": 15,
                    "appliances": [{"type": "WASHBASIN"}, {"type": "SHOWER", "count": 2}]}]}
                """, 200);
        assertThat(net.get("totalFlow").get("applianceCount").asInt()).isEqualTo(5);
        assertThat(net.get("sections")).hasSize(3);
        JsonNode col = net.get("sections").get(0);
        assertThat(col.get("sized").asBoolean()).isFalse();
        assertThat(col.get("hydraulics").get("designation").asText()).isEqualTo("26x3");
        assertThat(net.get("sections").get(1).get("sized").asBoolean()).isTrue();
        assertThat(net.get("terminals")).hasSize(2);
        String critical = net.get("criticalTerminalId").asText();
        assertThat(critical).isIn("CUIS", "SDE");
        double residual = net.get("criticalResidualPressureBar").asDouble();
        assertThat(residual).isCloseTo(3 - net.get("criticalRequiredOriginPressureBar").asDouble(), within(1e-3));
        assertThat(residual).isLessThan(3 - 0.39); // au moins la hauteur statique de 4 m
    }

    @Test
    void inconsistentInputIs400WithReadableMessage() throws Exception {
        JsonNode unknown = post("/sections/pressure-drop", """
                {"flowLs": 0.2, "lengthM": 1, "pipe": {"material": "PEX", "designation": "17x2"}}
                """, 400);
        assertThat(unknown.get("message").asText()).contains("designation inconnue").contains("16x1.5");

        JsonNode both = post("/flows/probable", """
                {"appliances": [{"type": "SHOWER", "count": 4}], "imposedCoefficient": 0.5, "coefficientFactor": 1.25}
                """, 400);
        assertThat(both.get("message").asText()).contains("s'excluent");

        JsonNode tooSmall = post("/sections/sizing", """
                {"flowLs": 10, "material": "PEX", "criteria": {"maxVelocityMs": 1}}
                """, 400);
        assertThat(tooSmall.get("message").asText()).contains("aucun tube");

        JsonNode validation = post("/flows/probable", """
                {"appliances": [], "imposedCoefficient": 2}
                """, 400);
        // Gestionnaire global de la plateforme : code VALIDATION_ERROR, messages sans nom de champ.
        assertThat(validation.get("error").asText()).isEqualTo("VALIDATION_ERROR");

        JsonNode noAppliance = post("/networks/pressure-drop", """
                {"sections": [{"id": "A", "lengthM": 1, "pipe": {"innerDiameterMm": 14, "roughnessMm": 0.0015}}]}
                """, 400);
        assertThat(noAppliance.get("message").asText()).contains("au moins un appareil");
    }

    @Test
    void catalogAndOpenApiRequireTheirOwnScope() throws Exception {
        assertThat(rest.getForEntity(BASE + "/catalog", String.class).getStatusCode().value()).isEqualTo(401);
        assertThat(rest.getForEntity(BASE + "/openapi.json", String.class).getStatusCode().value()).isEqualTo(401);
        String cvcKey = key("cvc-gaines");
        assertThat(get(BASE + "/catalog", cvcKey).getStatusCode().value()).isEqualTo(403);
        assertThat(get("/cvc-gaines/v1/catalog", rawKey).getStatusCode().value()).isEqualTo(403);

        JsonNode catalog = objectMapper.readTree(get(BASE + "/catalog", rawKey).getBody());
        assertThat(catalog.get("appliances")).isNotEmpty();
        assertThat(catalog.get("materials")).hasSize(3);
        assertThat(catalog.get("defaultTemperatureC").asDouble()).isEqualTo(10.0);
        assertThat(catalog.get("reviewStatus").asText()).contains("relire");

        JsonNode openApi = objectMapper.readTree(get(BASE + "/openapi.json", rawKey).getBody());
        assertThat(openApi.get("info").get("title").asText()).isEqualTo("plb-sanitaire");
        assertThat(openApi.get("paths").has(BASE + "/networks/pressure-drop")).isTrue();
        openApi.get("paths").fieldNames().forEachRemaining(p -> assertThat(p).startsWith(BASE + "/"));
        assertThat(openApi.get("paths").has(BASE + "/openapi.json")).isFalse();

        // Le contrat cvc-gaines reste servi, et seulement le sien.
        JsonNode cvc = objectMapper.readTree(get("/cvc-gaines/v1/openapi.json", cvcKey).getBody());
        assertThat(cvc.get("info").get("title").asText()).isEqualTo("cvc-gaines");
        cvc.get("paths").fieldNames().forEachRemaining(p -> assertThat(p).startsWith("/cvc-gaines/v1/"));
    }

    @Test
    void internalOpenApiDocumentsAreNotReachable() {
        for (String path : List.of("/tools-openapi", "/tools-openapi/plb-sanitaire", "/tools-openapi/cvc-gaines")) {
            assertThat(get(path, rawKey).getStatusCode().value()).as(path).isIn(401, 403);
        }
    }

    private ResponseEntity<String> get(String path, String apiKey) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(apiKey);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    private JsonNode post(String path, String json, int expectedStatus) throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(rawKey);
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> response = rest.exchange(BASE + path, HttpMethod.POST,
                new HttpEntity<>(json, headers), String.class);
        assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(expectedStatus);
        return objectMapper.readTree(response.getBody());
    }
}
