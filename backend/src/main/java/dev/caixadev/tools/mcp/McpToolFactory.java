package dev.caixadev.tools.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.victools.jsonschema.generator.Option;
import com.github.victools.jsonschema.generator.OptionPreset;
import com.github.victools.jsonschema.generator.SchemaGenerator;
import com.github.victools.jsonschema.generator.SchemaGeneratorConfigBuilder;
import com.github.victools.jsonschema.generator.SchemaVersion;
import com.github.victools.jsonschema.module.jakarta.validation.JakartaValidationModule;
import com.github.victools.jsonschema.module.jakarta.validation.JakartaValidationOption;
import com.github.victools.jsonschema.module.swagger2.Swagger2Module;
import io.modelcontextprotocol.server.McpStatelessServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;

import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Fabrique d'outils MCP commune aux outils de calcul ({@code cvc-gaines},
 * {@code plb-sanitaire}) : schema d'entree genere depuis le DTO REST
 * (contraintes Jakarta et descriptions {@code @Schema} comprises), validation
 * Jakarta (messages en francais), appel du service, resultat structure.
 *
 * <ul>
 *   <li>Une entree invalide ou une {@link IllegalArgumentException} du moteur
 *       devient une erreur d'outil dont le message est destine a l'utilisateur.</li>
 *   <li>Toute autre exception est journalisee et rendue par un message
 *       generique, sans detail interne.</li>
 * </ul>
 */
@Slf4j
public final class McpToolFactory {

    private static final McpSchema.ToolAnnotations READ_ONLY =
            new McpSchema.ToolAnnotations(null, true, false, true, false, null);

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final SchemaGenerator schemas;

    public McpToolFactory(ObjectMapper objectMapper, Validator validator) {
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.schemas = schemaGenerator();
    }

    /** Entree vide (outil sans parametre). */
    public record Empty() {
    }

    /** Outil en lecture seule (calcul pur, idempotent). */
    public <I> SyncToolSpecification readOnly(String name, String title, String description, Class<I> input,
                                              Function<I, ?> call) {
        @SuppressWarnings("unchecked")
        Map<String, Object> schema = objectMapper.convertValue(schemas.generateSchema(input), Map.class);
        schema.remove("$schema");
        McpSchema.Tool tool = McpSchema.Tool.builder()
                .name(name)
                .title(title)
                .description(description)
                .inputSchema(schema)
                .annotations(READ_ONLY)
                .build();
        return new SyncToolSpecification(tool, (context, request) -> handle(name, input, call, request));
    }

    private <I> McpSchema.CallToolResult handle(String name, Class<I> input, Function<I, ?> call,
                                                McpSchema.CallToolRequest request) {
        I args;
        try {
            args = objectMapper.convertValue(request.arguments() == null ? Map.of() : request.arguments(), input);
        } catch (IllegalArgumentException e) {
            return error("Arguments invalides : la structure ne correspond pas au schema de l'outil.");
        }
        Set<ConstraintViolation<I>> violations = validator.validate(args);
        if (!violations.isEmpty()) {
            return error("Arguments invalides : " + violations.stream()
                    .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                    .map(v -> v.getPropertyPath() + " " + v.getMessage())
                    .collect(Collectors.joining(", ")));
        }
        try {
            Object result = call.apply(args);
            return McpSchema.CallToolResult.builder()
                    .structuredContent(objectMapper.convertValue(result, Map.class))
                    .addTextContent(objectMapper.writeValueAsString(result))
                    .isError(false)
                    .build();
        } catch (IllegalArgumentException e) {
            // Erreur de saisie detectee par le moteur : message destine a l'utilisateur.
            return error(e.getMessage());
        } catch (Exception e) {
            log.error("Outil MCP {} : erreur inattendue", name, e);
            return error("Erreur interne lors du calcul.");
        }
    }

    private static McpSchema.CallToolResult error(String message) {
        return McpSchema.CallToolResult.builder().addTextContent(message).isError(true).build();
    }

    private static SchemaGenerator schemaGenerator() {
        SchemaGeneratorConfigBuilder config = new SchemaGeneratorConfigBuilder(SchemaVersion.DRAFT_2020_12,
                OptionPreset.PLAIN_JSON)
                .with(new JakartaValidationModule(JakartaValidationOption.NOT_NULLABLE_FIELD_IS_REQUIRED,
                        JakartaValidationOption.INCLUDE_PATTERN_EXPRESSIONS))
                .with(new Swagger2Module())
                .with(Option.FORBIDDEN_ADDITIONAL_PROPERTIES_BY_DEFAULT);
        return new SchemaGenerator(config.build());
    }
}
