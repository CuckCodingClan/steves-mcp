package dev.ccc.stevesmcp.core.tool;

import dev.ccc.stevesmcp.core.port.Capability;
import io.modelcontextprotocol.spec.McpSchema;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One tool as the MCP client sees it. Every tool is read-only: there is no flag to say otherwise, the annotations
 * are always {@code readOnlyHint: true}. The input schema is an object with {@code additionalProperties: false}
 * and an explicit {@code required} list.
 */
public record ToolDescriptor(String name, String description, McpSchema.JsonSchema inputSchema, Capability capability) {

    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9]*(_[a-z0-9]+)*");

    public ToolDescriptor {
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(inputSchema, "inputSchema");
        Objects.requireNonNull(capability, "capability");
        if (name == null || !NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("tool name must be snake_case: " + name);
        }
        if (!"object".equals(inputSchema.type())) {
            throw new IllegalArgumentException("input schema must be an object: " + name);
        }
        if (!Boolean.FALSE.equals(inputSchema.additionalProperties())) {
            throw new IllegalArgumentException("input schema must set additionalProperties false: " + name);
        }
        if (inputSchema.required() == null) {
            throw new IllegalArgumentException("input schema must list required explicitly: " + name);
        }
        if (inputSchema.properties() != null) {
            inputSchema.properties().keySet().forEach(key -> {
                if (!NAME.matcher(key).matches()) {
                    throw new IllegalArgumentException("argument name must be snake_case: " + key);
                }
            });
        }
    }

    /** An object schema that rejects unknown arguments. */
    public static McpSchema.JsonSchema schema(Map<String, Object> properties, List<String> required) {
        return McpSchema.JsonSchema.builder()
                .type("object")
                .properties(properties)
                .required(required)
                .additionalProperties(false)
                .build();
    }

    public McpSchema.ToolAnnotations annotations() {
        return McpSchema.ToolAnnotations.builder()
                .readOnlyHint(true)
                .destructiveHint(false)
                .idempotentHint(true)
                .openWorldHint(false)
                .build();
    }

    public McpSchema.Tool toTool() {
        return McpSchema.Tool.builder()
                .name(name)
                .description(description)
                .inputSchema(inputSchema)
                .annotations(annotations())
                .build();
    }
}
