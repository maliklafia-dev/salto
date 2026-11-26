package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.copilot.CapabilityCall;
import com.amundi.foa.pretrade.application.copilot.CopilotRequest;
import com.amundi.foa.pretrade.application.port.in.HandleCopilotRequestUseCase;
import com.amundi.foa.pretrade.infrastructure.ai.ChatAnswer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ChatController {

    static final int MAX_MESSAGE_LENGTH = 2000;
    private static final Pattern CONVERSATION_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");
    private static final Pattern PORTFOLIO_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");
    private static final Pattern CAPABILITY_ID = Pattern.compile("[a-z_]{1,64}");
    private static final Pattern ANSWER_ID = Pattern.compile("[a-f0-9-]{1,64}");

    private final ObjectMapper json = new ObjectMapper();

    private final HandleCopilotRequestUseCase copilot;
    private final String defaultPortfolioId;

    public ChatController(HandleCopilotRequestUseCase copilot, @Value("${copilot.default-portfolio-id}") String defaultPortfolioId) {
        this.copilot = copilot;
        this.defaultPortfolioId = defaultPortfolioId;
    }

    public record ChatRequest(String conversationId, String message, String portfolioId, Command command, String reverify) {
    }

    public record Command(String capability, Map<String, Object> arguments) {
    }

    @PostMapping("/chat")
    public ChatAnswer chat(@RequestBody ChatRequest request) {
        String message = request.message() == null ? "" : request.message().strip();
        boolean reverify = request.reverify() != null;
        if (reverify && !ANSWER_ID.matcher(request.reverify()).matches()) {
            throw new InvalidRequestException("The answer to re-verify must be a plain identifier");
        }
        if (!reverify && message.isEmpty() || message.length() > MAX_MESSAGE_LENGTH) {
            throw new InvalidRequestException("Message must contain between 1 and " + MAX_MESSAGE_LENGTH + " characters");
        }
        String conversationId = request.conversationId() != null && CONVERSATION_ID.matcher(request.conversationId()).matches()
                ? request.conversationId()
                : UUID.randomUUID().toString();
        String portfolioId = request.portfolioId() == null || request.portfolioId().isBlank()
                ? defaultPortfolioId
                : request.portfolioId();
        if (!PORTFOLIO_ID.matcher(portfolioId).matches()) {
            throw new InvalidRequestException("Portfolio id must be a plain identifier of at most 64 characters");
        }
        if (reverify) {
            return ChatAnswer.of(copilot.handle(CopilotRequest.reverify(conversationId, portfolioId, request.reverify())));
        }
        CapabilityCall command = toCall(request.command());
        return ChatAnswer.of(copilot.handle(new CopilotRequest(conversationId, message, portfolioId, command)));
    }

    @GetMapping("/copilot/status")
    public Map<String, Object> status() {
        return Map.of("llmEnabled", copilot.isLanguageModelAvailable(), "defaultPortfolioId", defaultPortfolioId, "mcpEndpoint", "/sse");
    }

    private CapabilityCall toCall(Command command) {
        if (command == null) {
            return null;
        }
        if (command.capability() == null || !CAPABILITY_ID.matcher(command.capability()).matches()) {
            throw new InvalidRequestException("Command capability must be a plain identifier of at most 64 characters");
        }
        try {
            String arguments = command.arguments() == null ? "{}" : json.writeValueAsString(command.arguments());
            return new CapabilityCall(command.capability(), arguments);
        } catch (JsonProcessingException invalid) {
            throw new InvalidRequestException("Command arguments must be a JSON object");
        }
    }
}
