package com.armastay.ai.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Checks a model answer against the small JSON Schema subset the project sends
 * (type, properties, items, enum) and returns a clean copy.
 * Unknown keys are dropped; a missing key becomes null when null is allowed, so the
 * json_object fallback (no strict mode) gives the same shape as json_schema.
 */
public final class StructuredOutputValidator {

    private StructuredOutputValidator() {
    }

    public static JsonNode validate(JsonNode value, JsonNode schema) {
        return check(value, schema, "$");
    }

    private static JsonNode check(JsonNode value, JsonNode schema, String path) {
        List<String> types = types(schema);
        if (value == null || value.isNull() || value.isMissingNode()) {
            if (types.isEmpty() || types.contains("null")) {
                return JsonNodeFactory.instance.nullNode();
            }
            throw invalid(path + " is required");
        }
        JsonNode allowed = schema.path("enum");
        if (allowed.isArray() && !contains(allowed, value)) {
            throw invalid(path + " is not one of " + allowed);
        }
        if (value.isObject() && types.contains("object")) {
            ObjectNode clean = JsonNodeFactory.instance.objectNode();
            Iterator<Map.Entry<String, JsonNode>> properties = schema.path("properties").fields();
            while (properties.hasNext()) {
                Map.Entry<String, JsonNode> property = properties.next();
                clean.set(property.getKey(), check(value.get(property.getKey()), property.getValue(), path + "." + property.getKey()));
            }
            return clean;
        }
        if (value.isArray() && types.contains("array")) {
            ArrayNode clean = JsonNodeFactory.instance.arrayNode();
            for (int index = 0; index < value.size(); index++) {
                clean.add(check(value.get(index), schema.path("items"), path + "[" + index + "]"));
            }
            return clean;
        }
        if ((value.isTextual() && types.contains("string"))
                || (value.isBoolean() && types.contains("boolean"))
                || (value.isIntegralNumber() && (types.contains("integer") || types.contains("number")))
                || (value.isNumber() && types.contains("number"))
                // Some models write 2.0 for an integer field.
                || (value.isNumber() && types.contains("integer") && value.asDouble() == Math.rint(value.asDouble()))) {
            return value.isNumber() && types.contains("integer") && !types.contains("number")
                    ? JsonNodeFactory.instance.numberNode(value.asLong())
                    : value;
        }
        throw invalid(path + " should be " + types + " but is " + value.getNodeType());
    }

    private static List<String> types(JsonNode schema) {
        JsonNode type = schema == null ? null : schema.get("type");
        List<String> types = new ArrayList<>();
        if (type == null) {
            return types;
        }
        if (type.isArray()) {
            type.forEach(item -> types.add(item.asText()));
        } else {
            types.add(type.asText());
        }
        return types;
    }

    private static boolean contains(JsonNode values, JsonNode value) {
        for (JsonNode allowed : values) {
            if (allowed.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static LlmException invalid(String message) {
        return new LlmException(LlmFailureType.INVALID_STRUCTURED_OUTPUT, "Structured output: " + message);
    }
}
