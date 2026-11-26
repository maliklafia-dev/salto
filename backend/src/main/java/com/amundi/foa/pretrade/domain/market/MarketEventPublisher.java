package com.amundi.foa.pretrade.domain.market;

public interface MarketEventPublisher {

    void publish(MarketEvent event);
}
