package dev.ccc.stevesmcp.core.tool;

import dev.ccc.stevesmcp.core.text.UntrustedText;
import io.modelcontextprotocol.json.schema.JsonSchemaValidator;

import java.util.Map;

/** Keeps SDK validation enabled, but bounds and cleans its client-facing diagnostics. */
public record SafeSchemaValidator(JsonSchemaValidator delegate) implements JsonSchemaValidator {
    @Override
    public ValidationResponse validate(Map<String, Object> schema, Object value) {
        ValidationResponse result = delegate.validate(schema, value);
        return result.valid() ? result : ValidationResponse.asInvalid(UntrustedText.clean(result.errorMessage(), 240));
    }

    @Override
    public ValidationResponse validateSchema(Map<String, Object> schema) {
        return delegate.validateSchema(schema);
    }
}
