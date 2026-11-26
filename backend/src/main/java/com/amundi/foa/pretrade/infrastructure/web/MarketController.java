package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.market.MarketDataService;
import com.amundi.foa.pretrade.application.market.ProviderStatus;
import com.amundi.foa.pretrade.application.market.QuoteBoardRefresher;
import com.amundi.foa.pretrade.application.port.in.MarketDataQuery;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.MarketEvent.QuoteBoard;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Sourced;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/market")
public class MarketController {

    private static final Pattern PLAIN_ID = Pattern.compile("[A-Za-z0-9.-]{1,32}");

    private final MarketDataQuery market;
    private final QuoteBoardRefresher boards;
    private final MarketStreamHub hub;

    public MarketController(MarketDataQuery market, QuoteBoardRefresher boards, MarketStreamHub hub) {
        this.market = market;
        this.boards = boards;
        this.hub = hub;
    }

    @GetMapping("/quotes")
    public QuoteBoard quotes(@RequestParam String portfolioId) {
        return boards.board(plain(portfolioId));
    }

    @GetMapping("/history")
    public Sourced<PriceHistory> history(@RequestParam String instrument, @RequestParam(defaultValue = "260") int days) {
        requireDays(days, MarketDataService.MAX_DAYS);
        return market.dailyCloses(InstrumentId.of(plain(instrument)), days);
    }

    @GetMapping("/news")
    public Sourced<List<NewsItem>> news(@RequestParam String instrument, @RequestParam(defaultValue = "7") int days) {
        requireDays(days, MarketDataService.MAX_NEWS_DAYS);
        return market.news(InstrumentId.of(plain(instrument)), days);
    }

    @GetMapping("/fundamentals")
    public Sourced<Fundamentals> fundamentals(@RequestParam String instrument) {
        return market.fundamentals(InstrumentId.of(plain(instrument)));
    }

    @GetMapping("/status")
    public List<ProviderStatus> status() {
        return market.providers();
    }

    @GetMapping("/stream")
    public SseEmitter stream(@RequestParam String portfolioId) {
        String fund = plain(portfolioId);
        boards.requireFund(fund);
        SseEmitter emitter;
        try {
            emitter = hub.subscribe(fund);
        } catch (IllegalStateException full) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Too many market stream subscribers");
        }
        hub.sendTo(emitter, boards.board(fund));
        return emitter;
    }

    private static void requireDays(int days, int maximum) {
        if (days < 1 || days > maximum) {
            throw new InvalidRequestException("Days must be between 1 and " + maximum);
        }
    }

    private static String plain(String value) {
        if (value == null || !PLAIN_ID.matcher(value).matches()) {
            throw new InvalidRequestException("Identifiers must be plain values of at most 32 characters");
        }
        return value;
    }
}
