package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import com.amundi.foa.pretrade.domain.market.ProviderException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;

final class JsonSupport {

    private static final ObjectMapper JSON = new ObjectMapper();

    private JsonSupport() {
    }

    static JsonNode read(String body) {
        try {
            return JSON.readTree(body);
        } catch (JsonProcessingException invalid) {
            throw new ProviderException(ProviderException.Reason.INVALID_PAYLOAD, "Malformed JSON");
        }
    }

    static BigDecimal positive(JsonNode node) {
        if (node == null || !node.isNumber()) {
            return null;
        }
        BigDecimal value = node.decimalValue();
        return value.signum() > 0 ? value : null;
    }

    static BigDecimal number(JsonNode node) {
        return node == null || !node.isNumber() ? null : node.decimalValue();
    }
}
