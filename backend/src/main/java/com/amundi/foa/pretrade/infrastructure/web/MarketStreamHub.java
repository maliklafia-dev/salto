package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.domain.market.MarketEvent;
import com.amundi.foa.pretrade.domain.market.MarketEventPublisher;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Keeps the server-sent event subscribers of each fund, bounded in number, and pushes market events to them.
 */
public class MarketStreamHub implements MarketEventPublisher {

    public static final int MAX_SUBSCRIBERS = 20;

    private final Supplier<SseEmitter> emitters;
    private final int maxSubscribers;
    private final List<Subscriber> subscribers = new CopyOnWriteArrayList<>();

    public MarketStreamHub(Supplier<SseEmitter> emitters, int maxSubscribers) {
        this.emitters = emitters;
        this.maxSubscribers = maxSubscribers;
    }

    public synchronized SseEmitter subscribe(String portfolioId) {
        if (subscribers.size() >= maxSubscribers) {
            throw new IllegalStateException("Too many market stream subscribers");
        }
        SseEmitter emitter = emitters.get();
        Subscriber subscriber = new Subscriber(portfolioId, emitter);
        emitter.onCompletion(() -> subscribers.remove(subscriber));
        emitter.onTimeout(() -> {
            subscribers.remove(subscriber);
            emitter.complete();
        });
        emitter.onError(error -> subscribers.remove(subscriber));
        subscribers.add(subscriber);
        return emitter;
    }

    public Set<String> watchedPortfolios() {
        return subscribers.stream().map(Subscriber::portfolioId).collect(Collectors.toSet());
    }

    public int subscribers() {
        return subscribers.size();
    }

    public void sendTo(SseEmitter emitter, MarketEvent event) {
        try {
            emitter.send(SseEmitter.event().name(eventName(event)).data(event));
        } catch (IOException | IllegalStateException gone) {
            subscribers.removeIf(subscriber -> subscriber.emitter() == emitter);
        }
    }

    private static String eventName(MarketEvent event) {
        return event instanceof MarketEvent.QuoteBoard ? "quotes" : "market";
    }

    @Override
    public void publish(MarketEvent event) {
        String name = eventName(event);
        for (Subscriber subscriber : subscribers) {
            if (!subscriber.portfolioId().equals(event.portfolioId())) {
                continue;
            }
            try {
                subscriber.emitter().send(SseEmitter.event().name(name).data(event));
            } catch (IOException | IllegalStateException gone) {
                subscribers.remove(subscriber);
            }
        }
    }

    private record Subscriber(String portfolioId, SseEmitter emitter) {
    }
}
