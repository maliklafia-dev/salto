package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.copilot.CapabilityCall;
import com.amundi.foa.pretrade.application.copilot.CapabilityExecutor;
import com.amundi.foa.pretrade.application.copilot.CopilotWidget;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import org.springframework.ai.tool.ToolCallback;

/**
 * Runs one capability through the same tool callback the model uses, so a direct command gets the same argument
 * parsing, validation and widgets as a tool call, without calling the model. The active fund validated by the
 * caller always wins over a fund named in the arguments.
 */
public class ToolCallbackCapabilityExecutor implements CapabilityExecutor {

    private static final String PORTFOLIO_ID = "portfolioId";
    private final CopilotCapabilities capabilities;
    private final ObjectMapper json = new ObjectMapper();

    public ToolCallbackCapabilityExecutor(CopilotCapabilities capabilities) {
        this.capabilities = capabilities;
    }

    @Override
    public List<CopilotWidget> execute(CapabilityCall call, String portfolioId) {
        WidgetCollector widgets = WidgetCollector.recording();
        ToolCallback callback = capabilities.toolCallback(widgets, call.capabilityId())
                .orElseThrow(() -> new InvalidRequestException("Unknown capability: " + call.capabilityId()));
        ObjectNode arguments = parse(call.argumentsJson());
        arguments.put(PORTFOLIO_ID, portfolioId);
        try {
            callback.call(arguments.toString());
        } catch (IllegalArgumentException | IllegalStateException unconvertible) {
            throw new InvalidRequestException("Invalid arguments for " + call.capabilityId());
        }
        return widgets.widgets().stream().map(widget -> new CopilotWidget(widget.type(), widget.data())).toList();
    }

    private ObjectNode parse(String argumentsJson) {
        try {
            JsonNode node = json.readTree(argumentsJson);
            if (node instanceof ObjectNode object) {
                return object;
            }
        } catch (JsonProcessingException malformed) {
            throw new InvalidRequestException("Capability arguments must be a JSON object");
        }
        throw new InvalidRequestException("Capability arguments must be a JSON object");
    }
}
