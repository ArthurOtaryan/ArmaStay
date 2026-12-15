package com.armastay.ai.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructuredOutputValidatorTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private JsonNode json(String text) throws Exception {
        return mapper.readTree(text);
    }

    private final String schema = """
            {"type":"object","properties":{
              "city":{"type":["string","null"]},
              "adults":{"type":["integer","null"]},
              "kind":{"type":["string","null"],"enum":["HOTEL","HOUSE",null]},
              "more":{"type":"boolean"},
              "events":{"type":"array","items":{"type":"object","properties":{"title":{"type":"string"}}}}
            }}
            """;

    @Test
    void keepsKnownFieldsDropsUnknownAndFillsMissingNullables() throws Exception {
        JsonNode clean = StructuredOutputValidator.validate(
                json("{\"city\":\"Yerevan\",\"adults\":2.0,\"more\":false,\"events\":[{\"title\":\"A\",\"x\":1}],\"extra\":1}"),
                json(schema));

        assertEquals("Yerevan", clean.get("city").asText());
        assertTrue(clean.get("adults").isIntegralNumber(), "2.0 for an integer field becomes 2");
        assertTrue(clean.get("kind").isNull());
        assertFalse(clean.has("extra"));
        assertFalse(clean.get("events").get(0).has("x"));
    }

    @Test
    void rejectsWrongTypesEnumsAndMissingRequiredValues() throws Exception {
        assertThrows(LlmException.class, () -> StructuredOutputValidator.validate(
                json("{\"city\":5,\"more\":false,\"events\":[]}"), json(schema)));
        assertThrows(LlmException.class, () -> StructuredOutputValidator.validate(
                json("{\"kind\":\"CASTLE\",\"more\":false,\"events\":[]}"), json(schema)));
        LlmException missing = assertThrows(LlmException.class, () -> StructuredOutputValidator.validate(
                json("{\"events\":[]}"), json(schema)));
        assertEquals(LlmFailureType.INVALID_STRUCTURED_OUTPUT, missing.getFailureType());
    }
}
