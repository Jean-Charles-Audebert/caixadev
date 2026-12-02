package dev.caixadev.tools.plbsanitaire.mcp;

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

/** Protocole MCP (JSON-RPC sur HTTP, sans etat) du serveur plb-sanitaire, avec une vraie cle d'API. */
@SpringBootTest(classes = HomeApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class PlbSanitaireMcpHttpTest {

    private static final String MCP = "/plb-sanitaire/mcp";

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
    void cleanUp() {
        keys.forEach(apiKeyJpaRepository::deleteById);
        keys.clear();
    }

    private String key(String scope) {
        ApiKeySecret.Generated g = ApiKeySecret.generate();
        ApiKey saved = apiKeyRepository.save(new ApiKey(UUID.randomUUID(), "mcp-test", g.keyPrefix(),
                ApiKeySecret.hash(g.rawKey()), List.of(scope), "test@example.test", Instant.now(), null, null, null));
        keys.add(saved.id());
        return g.rawKey();
    }

    @Test
    void initializeAndListTools() throws Exception {
        JsonNode init = rpc(rawKey, """
                {"jsonrpc": "2.0", "id": 1, "method": "initialize",
                 "params": {"protocolVersion": "2025-06-18", "capabilities": {},
                            "clientInfo": {"name": "test", "version": "1"}}}
                """).get("result");
        assertThat(init.get("serverInfo").get("name").asText()).isEqualTo("plb-sanitaire");
        assertThat(init.get("instructions").asText()).contains("l/s").contains("DTU 60.11");

        JsonNode tools = rpc(rawKey, """
                {"jsonrpc": "2.0", "id": 2, "method": "tools/list", "params": {}}
                """).get("result").get("tools");
        assertThat(tools).hasSize(5);
        List<String> names = new ArrayList<>();
        tools.forEach(t -> {
            names.add(t.get("name").asText());
            assertThat(t.get("annotations").get("readOnlyHint").asBoolean()).isTrue();
        });
        assertThat(names).containsExactlyInAnyOrder("plb_sanitaire_probable_flow",
                "plb_sanitaire_section_pressure_drop", "plb_sanitaire_pipe_sizing",
                "plb_sanitaire_network_pressure_drop", "plb_sanitaire_catalog");
    }

    @Test
    void toolsCallReturnsStructuredResultOrToolError() throws Exception {
        JsonNode ok = rpc(rawKey, """
                {"jsonrpc": "2.0", "id": 3, "method": "tools/call",
                 "params": {"name": "plb_sanitaire_probable_flow",
                            "arguments": {"appliances": [{"type": "SHOWER", "count": 10}]}}}
                """).get("result");
        assertThat(ok.get("isError").asBoolean()).isFalse();
        // 10 x 0,20 = 2 l/s ; y = 0,8 / 3.
        assertThat(ok.get("structuredContent").get("probableFlowLs").asDouble()).isCloseTo(0.5333, within(1e-4));

        JsonNode hotel = rpc(rawKey, """
                {"jsonrpc": "2.0", "id": 6, "method": "tools/call",
                 "params": {"name": "plb_sanitaire_probable_flow",
                            "arguments": {"appliances": [{"type": "SHOWER", "count": 16}], "coefficientFactor": 1.25}}}
                """).get("result");
        assertThat(hotel.get("isError").asBoolean()).isFalse();
        // 16 x 0,20 = 3,2 l/s ; y = 1 / racine(15).
        assertThat(hotel.get("structuredContent").get("coefficient").asDouble()).isCloseTo(0.2582, within(1e-4));
        assertThat(hotel.get("structuredContent").get("coefficientFactor").asDouble()).isEqualTo(1.25);

        JsonNode invalid = rpc(rawKey, """
                {"jsonrpc": "2.0", "id": 4, "method": "tools/call",
                 "params": {"name": "plb_sanitaire_pipe_sizing",
                            "arguments": {"flowLs": 0.3, "material": "COPPER", "criteria": {}}}}
                """).get("result");
        assertThat(invalid.get("isError").asBoolean()).isTrue();
        assertThat(invalid.get("content").get(0).get("text").asText()).contains("maxVelocityMs");
    }

    @Test
    void endpointRequiresThePlbSanitaireScope() {
        String body = """
                {"jsonrpc": "2.0", "id": 5, "method": "tools/list", "params": {}}
                """;
        assertThat(post(null, body).getStatusCode().value()).isEqualTo(401);
        assertThat(post(key("cvc-gaines"), body).getStatusCode().value()).isEqualTo(403);
    }

    private JsonNode rpc(String apiKey, String body) throws Exception {
        ResponseEntity<String> response = post(apiKey, body);
        assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(200);
        String payload = response.getBody();
        if (payload != null && payload.contains("data:")) {
            payload = payload.lines().filter(l -> l.startsWith("data:")).findFirst().orElseThrow().substring(5).trim();
        }
        return objectMapper.readTree(payload);
    }

    private ResponseEntity<String> post(String apiKey, String body) {
        HttpHeaders headers = new HttpHeaders();
        if (apiKey != null) {
            headers.setBearerAuth(apiKey);
        }
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM));
        return rest.exchange(MCP, HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
    }
}
