package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * Compares the tools exposed over MCP with a contract captured from the tool class before the interaction layer
 * existed: names, descriptions, parameters and required parameters must not drift.
 */
class McpToolContractTest {

    private final ObjectMapper json = new ObjectMapper();
    private final DemoWiring wiring = new DemoWiring();
    private final CopilotCapabilities capabilities = new CopilotCapabilities(new CopilotToolsFactory(wiring.queries,
            wiring.queries, wiring.preTrade, wiring.preTrade, wiring.preTrade, wiring.mandates, wiring.capacity,
            wiring.scenarios, wiring.views));

    @Test
    void the_mcp_tools_match_the_recorded_contract() throws IOException {
        JsonNode contract = contract();
        List<ToolDefinition> exposed = Arrays.stream(capabilities.mcpProvider().getToolCallbacks())
                .map(callback -> callback.getToolDefinition())
                .sorted(Comparator.comparing(ToolDefinition::name))
                .toList();

        assertThat(exposed).hasSize(contract.size());
        for (int index = 0; index < exposed.size(); index++) {
            ToolDefinition tool = exposed.get(index);
            JsonNode expected = contract.get(index);
            JsonNode schema = json.readTree(tool.inputSchema());
            assertThat(tool.name()).isEqualTo(expected.get("name").asText());
            assertThat(tool.description()).isEqualTo(expected.get("description").asText());
            assertThat(names(schema.path("properties").fieldNames())).containsExactlyInAnyOrder(texts(expected.get("parameters")).toArray(String[]::new));
            assertThat(texts(schema.path("required"))).containsExactlyInAnyOrder(texts(expected.get("required")).toArray(String[]::new));
        }
    }

    @Test
    void the_agents_see_the_same_contract_as_mcp_clients() {
        List<String> agentTools = capabilities.toolCallbacks(WidgetCollector.discarding(), capabilities.registry().ids()).stream()
                .map(callback -> callback.getToolDefinition().inputSchema()).sorted().toList();
        List<String> mcpTools = Arrays.stream(capabilities.mcpProvider().getToolCallbacks())
                .map(callback -> callback.getToolDefinition().inputSchema()).sorted().toList();

        assertThat(agentTools).containsExactlyElementsOf(mcpTools);
    }

    private JsonNode contract() throws IOException {
        try (InputStream input = getClass().getResourceAsStream("/mcp-tool-contract.json")) {
            return json.readTree(input);
        }
    }

    private static List<String> names(java.util.Iterator<String> iterator) {
        List<String> names = new ArrayList<>();
        iterator.forEachRemaining(names::add);
        return names;
    }

    private static List<String> texts(JsonNode array) {
        List<String> values = new ArrayList<>();
        array.elements().forEachRemaining(node -> values.add(node.asText()));
        return values;
    }
}
