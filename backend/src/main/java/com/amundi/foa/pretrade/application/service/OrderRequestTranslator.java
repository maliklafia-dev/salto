package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Side;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Validates caller orders at the boundary and turns them into domain orders.
 */
public class OrderRequestTranslator {

    public static final int MAX_ORDERS = 20;
    static final int MAX_REFERENCE_LENGTH = 100;
    static final BigDecimal MIN_AMOUNT = BigDecimal.ONE;
    static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000");

    private final InstrumentResolver resolver;

    public OrderRequestTranslator(InstrumentResolver resolver) {
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    public List<ProposedOrder> translate(List<OrderRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new InvalidRequestException("At least one order is required");
        }
        if (requests.size() > MAX_ORDERS) {
            throw new InvalidRequestException("At most " + MAX_ORDERS + " orders per request");
        }
        return requests.stream().map(this::translate).toList();
    }

    private ProposedOrder translate(OrderRequest request) {
        if (request == null) {
            throw new InvalidRequestException("Order must not be empty");
        }
        Side side = side(request.side());
        String reference = request.instrument() == null ? "" : request.instrument().strip();
        if (reference.isEmpty() || reference.length() > MAX_REFERENCE_LENGTH) {
            throw new InvalidRequestException("Instrument reference must contain between 1 and " + MAX_REFERENCE_LENGTH + " characters");
        }
        BigDecimal amount = request.amountEur();
        if (amount == null || amount.compareTo(MIN_AMOUNT) < 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new InvalidRequestException("Order amount must be between 1 EUR and 1 bn EUR");
        }
        if (request.limitPrice() != null && request.limitPrice().signum() <= 0) {
            throw new InvalidRequestException("Limit price must be positive");
        }
        Money limit = request.limitPrice() == null ? null : new Money(request.limitPrice());
        return new ProposedOrder(side, resolver.resolve(reference).id(), new Money(amount), limit);
    }

    private static Side side(String side) {
        String normalized = side == null ? "" : side.strip().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "BUY", "ACHAT" -> Side.BUY;
            case "SELL", "VENTE" -> Side.SELL;
            default -> throw new InvalidRequestException("Order side must be BUY or SELL, got '" + side + "'");
        };
    }
}
