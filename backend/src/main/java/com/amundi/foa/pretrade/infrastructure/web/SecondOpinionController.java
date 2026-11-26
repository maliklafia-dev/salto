package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.opinion.OpinionMode;
import com.amundi.foa.pretrade.application.opinion.OpinionUnavailableException;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.SecondOpinionUseCase;
import com.amundi.foa.pretrade.application.service.InstrumentResolver;
import com.amundi.foa.pretrade.application.service.OrderRequestTranslator;
import com.amundi.foa.pretrade.domain.opinion.OpinionThresholds;
import com.amundi.foa.pretrade.domain.opinion.OpinionWeights;
import com.amundi.foa.pretrade.domain.opinion.SecondOpinion;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/portfolios/{portfolioId}/second-opinion")
public class SecondOpinionController {
    private final SecondOpinionUseCase secondOpinion;
    private final OrderRequestTranslator translator;

    public SecondOpinionController(SecondOpinionUseCase secondOpinion, InstrumentCatalog catalog) {
        this.secondOpinion = secondOpinion;
        this.translator = new OrderRequestTranslator(new InstrumentResolver(catalog));
    }

    public record WeightsRequest(Double quantRisk, Double news, Double fundamentals, Double technicals) {
        OpinionWeights validated() {
            if (quantRisk == null || news == null || fundamentals == null || technicals == null) {
                throw new InvalidRequestException("All four weights are required");
            }
            return new OpinionWeights(quantRisk, news, fundamentals, technicals);
        }
    }

    public record ThresholdsRequest(Double favorableMin, Double unfavorableMax) {
        OpinionThresholds validated() {
            if (favorableMin == null || unfavorableMax == null) {
                throw new InvalidRequestException("Both signal thresholds are required");
            }
            return new OpinionThresholds(favorableMin, unfavorableMax);
        }
    }

    public record EvaluateRequest(List<OrderRequest> orders, WeightsRequest weights, ThresholdsRequest thresholds, String mode) {
    }

    public record DivergenceRequest(String opinionId, String managerId, Boolean proceed, String justification) {
    }

    @PostMapping
    public SecondOpinion evaluate(@PathVariable String portfolioId, @RequestBody(required = false) EvaluateRequest request) {
        try {
            var orders = request == null || request.orders() == null || request.orders().isEmpty()
                    ? List.<com.amundi.foa.pretrade.domain.model.ProposedOrder>of() : translator.translate(request.orders());
            OpinionWeights weights = request == null || request.weights() == null ? OpinionWeights.DEFAULT : request.weights().validated();
            OpinionThresholds thresholds = request == null || request.thresholds() == null
                    ? OpinionThresholds.DEFAULT : request.thresholds().validated();
            OpinionMode mode = request == null || request.mode() == null
                    ? OpinionMode.FAST : OpinionMode.valueOf(request.mode().strip().toUpperCase(Locale.ROOT));
            return secondOpinion.evaluate(portfolioId, orders, weights, thresholds, mode);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidRequestException("Invalid opinion configuration or orders");
        } catch (OpinionUnavailableException unavailable) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, unavailable.getMessage());
        }
    }

    @PostMapping("/divergence")
    @ResponseStatus(HttpStatus.CREATED)
    public void recordDivergence(@PathVariable String portfolioId, @RequestBody DivergenceRequest request) {
        if (request == null || request.proceed() == null) {
            throw new InvalidRequestException("An explicit proceed or abandon decision is required");
        }
        secondOpinion.recordDivergence(portfolioId, request.opinionId(), request.managerId(), request.proceed(), request.justification());
    }
}

