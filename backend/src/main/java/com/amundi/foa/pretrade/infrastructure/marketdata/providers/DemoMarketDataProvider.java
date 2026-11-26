package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import com.amundi.foa.pretrade.domain.market.DailyClose;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.FundamentalMetric;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Provenance;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Sector;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Deterministic demo market data derived from the instrument catalog, used when no live provider answers. Prices
 * follow a seeded random walk with the instrument volatility and end at its reference price on the last business day.
 */
public class DemoMarketDataProvider implements MarketDataProvider {

    private static final double TRADING_DAYS = 252;
    private static final Map<Sector, double[]> SECTOR_FUNDAMENTALS = sectorFundamentals();
    private static final Map<Sector, List<String[]>> SECTOR_NEWS = sectorNews();
    private static final List<String[]> MACRO_NEWS = List.<String[]>of(
            new String[] {"ECB keeps rates unchanged and signals patience on cuts", "-0.5"},
            new String[] {"Euro area inflation eases slightly in the flash estimate", "1.5"});

    private final Clock clock;

    public DemoMarketDataProvider(Clock clock) {
        this.clock = clock;
    }

    @Override
    public String name() {
        return "demo";
    }

    @Override
    public boolean live() {
        return false;
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public Set<DataKind> kinds() {
        return Set.of(DataKind.values());
    }

    @Override
    public Optional<Quote> quote(Instrument instrument) {
        return Optional.of(new Quote(instrument.id(), instrument.price().amount(), instrument.currency(), provenance()));
    }

    @Override
    public Optional<PriceHistory> dailyCloses(Instrument instrument, int days) {
        Random random = new Random(instrument.id().value().hashCode());
        double sigma = instrument.volatility().doubleValue() / Math.sqrt(TRADING_DAYS);
        List<LocalDate> dates = businessDays(days);
        double[] prices = new double[days];
        prices[days - 1] = instrument.price().amount().doubleValue();
        for (int index = days - 1; index > 0; index--) {
            double logReturn = sigma * random.nextGaussian() - 0.5 * sigma * sigma;
            prices[index - 1] = prices[index] / Math.exp(logReturn);
        }
        List<DailyClose> closes = new ArrayList<>();
        for (int index = 0; index < days; index++) {
            BigDecimal close = index == days - 1 ? instrument.price().amount()
                    : BigDecimal.valueOf(prices[index]).setScale(4, RoundingMode.HALF_UP);
            closes.add(new DailyClose(dates.get(index), close));
        }
        return Optional.of(new PriceHistory(instrument.id(), closes, provenance()));
    }

    @Override
    public List<NewsItem> news(Instrument instrument, int days) {
        Instant now = clock.instant();
        List<NewsItem> items = new ArrayList<>();
        List<String[]> templates = new ArrayList<>(SECTOR_NEWS.getOrDefault(instrument.sector(), List.of()));
        templates.addAll(MACRO_NEWS);
        for (int index = 0; index < templates.size(); index++) {
            String[] template = templates.get(index);
            Instant published = now.minus(Duration.ofHours(6L + 20L * index));
            if (published.isBefore(now.minus(Duration.ofDays(days)))) {
                continue;
            }
            String headline = template[0].replace("{issuer}", instrument.issuer());
            items.add(new NewsItem("demo-" + instrument.id().value() + "-" + index, headline, "Demo headline for the proof of concept.",
                    "", "Demo wire", published, Double.valueOf(template[1]), provenance()));
        }
        return items;
    }

    @Override
    public Optional<Fundamentals> fundamentals(Instrument instrument) {
        double[] base = SECTOR_FUNDAMENTALS.getOrDefault(instrument.sector(), SECTOR_FUNDAMENTALS.get(Sector.DIVERSIFIED));
        Random random = new Random(instrument.id().value().hashCode() * 31L);
        Map<FundamentalMetric, BigDecimal> metrics = new EnumMap<>(FundamentalMetric.class);
        FundamentalMetric[] order = FundamentalMetric.values();
        for (int index = 0; index < order.length; index++) {
            double value = base[index] * (0.9 + 0.2 * random.nextDouble());
            metrics.put(order[index], BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP));
        }
        return Optional.of(new Fundamentals(instrument.id(), metrics, provenance()));
    }

    private Provenance provenance() {
        return Provenance.demo(clock.instant());
    }

    private List<LocalDate> businessDays(int count) {
        List<LocalDate> dates = new ArrayList<>();
        LocalDate date = LocalDate.now(clock).minusDays(1);
        while (dates.size() < count) {
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY) {
                dates.add(date);
            }
            date = date.minusDays(1);
        }
        Collections.reverse(dates);
        return dates;
    }

    private static Map<Sector, double[]> sectorFundamentals() {
        Map<Sector, double[]> table = new EnumMap<>(Sector.class);
        table.put(Sector.ENERGY, new double[] {8.5, 9.0, 0.45, 2.0, 5.2, 14.0});
        table.put(Sector.MATERIALS, new double[] {12.0, 8.0, 0.40, 1.5, 3.8, 11.0});
        table.put(Sector.INDUSTRIALS, new double[] {20.0, 9.5, 0.70, 6.0, 2.0, 16.0});
        table.put(Sector.CONSUMER_DISCRETIONARY, new double[] {22.0, 12.0, 0.50, 5.0, 1.8, 20.0});
        table.put(Sector.CONSUMER_STAPLES, new double[] {19.0, 10.0, 0.80, 3.0, 3.0, 18.0});
        table.put(Sector.HEALTH_CARE, new double[] {17.0, 15.0, 0.60, 4.5, 2.6, 17.0});
        table.put(Sector.FINANCIALS, new double[] {9.0, 22.0, 2.50, 4.0, 5.5, 11.0});
        table.put(Sector.INFORMATION_TECHNOLOGY, new double[] {32.0, 24.0, 0.30, 11.0, 0.9, 30.0});
        table.put(Sector.COMMUNICATION_SERVICES, new double[] {15.0, 11.0, 1.20, 2.5, 4.0, 12.0});
        table.put(Sector.UTILITIES, new double[] {14.0, 10.5, 1.40, 3.0, 4.8, 10.0});
        table.put(Sector.REAL_ESTATE, new double[] {16.0, 25.0, 1.10, 2.0, 4.5, 6.0});
        table.put(Sector.DIVERSIFIED, new double[] {15.0, 11.0, 0.80, 4.0, 3.0, 13.0});
        return table;
    }

    private static Map<Sector, List<String[]>> sectorNews() {
        Map<Sector, List<String[]>> news = new EnumMap<>(Sector.class);
        news.put(Sector.ENERGY, List.<String[]>of(new String[] {"Oil climbs as OPEC+ extends output cuts", "1.0"},
                new String[] {"{issuer} faces windfall tax debate in Europe", "-3.0"}));
        news.put(Sector.MATERIALS, List.<String[]>of(new String[] {"Metal prices slip on weaker Chinese demand", "-2.5"}));
        news.put(Sector.INFORMATION_TECHNOLOGY, List.<String[]>of(new String[] {"New export rules on advanced chips weigh on suppliers", "-3.5"},
                new String[] {"{issuer} order book beats expectations", "4.0"}));
        news.put(Sector.FINANCIALS, List.<String[]>of(new String[] {"European banks gain on higher-for-longer rates", "2.0"}));
        news.put(Sector.INDUSTRIALS, List.<String[]>of(new String[] {"European defence and grid spending lifts order intake", "3.0"}));
        news.put(Sector.CONSUMER_DISCRETIONARY, List.<String[]>of(new String[] {"Luxury demand in China stays soft", "-2.0"}));
        news.put(Sector.UTILITIES, List.<String[]>of(new String[] {"Power prices ease as gas storage stays high", "1.0"}));
        return news;
    }
}
