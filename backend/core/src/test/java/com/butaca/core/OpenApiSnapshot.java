package com.butaca.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The committed description of the API, to compare it with the JSON that the application writes. */
public final class OpenApiSnapshot {

    static final Path FILE = Path.of("../contracts/openapi/butaca-v1.json");

    private static final String REFERENCE = "#/components/schemas/";

    private final JsonNode schemas = JsonMapper.shared().readTree(FILE.toFile()).at("/components/schemas");

    /** Fails if the JSON has an unknown field, misses a required one or has another type of value. */
    public void assertDescribes(String schemaName, JsonNode json) {
        assertThat(schemas.has(schemaName)).as("Schema " + schemaName).isTrue();
        check(schemas.get(schemaName), json, schemaName);
    }

    private void check(JsonNode schema, JsonNode json, String path) {
        String reference = schema.path("$ref").asString("");
        if (!reference.isEmpty()) {
            check(schemas.get(reference.substring(REFERENCE.length())), json, path);
            return;
        }
        String type = schema.path("type").asString();
        assertThat(typeOf(json)).as(path).isEqualTo(type);
        if (schema.has("enum")) {
            assertThat(schema.get("enum").valueStream().map(JsonNode::asString))
                    .as(path)
                    .contains(json.asString());
        }
        if (type.equals("object")) {
            checkFields(schema, json, path);
        }
        if (type.equals("array")) {
            json.forEach(item -> check(schema.get("items"), item, path + "[]"));
        }
    }

    private void checkFields(JsonNode schema, JsonNode json, String path) {
        assertThat(json.propertyNames())
                .as(path)
                .containsAll(schema.path("required")
                        .valueStream()
                        .map(JsonNode::asString)
                        .toList())
                .isSubsetOf(schema.get("properties").propertyNames());
        for (Map.Entry<String, JsonNode> field : json.properties()) {
            check(schema.get("properties").get(field.getKey()), field.getValue(), path + "." + field.getKey());
        }
    }

    private static String typeOf(JsonNode json) {
        if (json.isIntegralNumber()) {
            return "integer";
        }
        return json.getNodeType().name().toLowerCase(Locale.ROOT);
    }
}
