package com.amundi.foa.pretrade.application.copilot;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks that every number and provider written in an agent reply comes from the data of its tool results. A written
 * number matches a tool value within half a unit of its last written decimal, directly, as a percent of a fraction,
 * or in thousands or millions of an amount. Dates, years, integers below 10, windows (an integer followed by days,
 * months or years) and confidence levels (95 or 99 percent after VaR, CVaR, confidence or level) are not checked.
 */
public final class FidelityVerifier {

    public static final List<String> PROVIDERS = List.of("yahoo", "stooq", "finnhub", "gdelt");
    private static final Pattern DATE = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b|\\b\\d{1,2}/\\d{1,2}/\\d{2,4}\\b");
    private static final Pattern GROUPED = Pattern.compile("(?<=\\d)[ \\u00a0\\u202f](?=\\d{3}(?!\\d))");
    private static final Pattern COMMA_GROUPED = Pattern.compile("\\b\\d{1,3}(?:,\\d{3}){2,}(?![\\d,])|\\b\\d{1,3}(?:,\\d{3})+(?=\\.\\d)");
    private static final Pattern NUMBER = Pattern.compile("(?<![\\p{L}\\d.,])-?\\d+(?:[.,]\\d+)?(?![\\p{L}\\d])(\\s?%)?");
    private static final Pattern LOSS_CONTEXT = Pattern.compile("(perte|pertes|baisse|recul|chute|repli|loss|losses|fall|falls|drop|"
            + "down|decline|negati|moins)[^.\\n]*$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final int MAX_DEPTH = 8;
    private static final int MAX_VALUES = 100_000;

    public Verification verify(String reply, List<Object> toolResults) {
        if (reply == null || reply.isBlank()) {
            return new Verification(true, 0, List.of());
        }
        List<Double> values = new ArrayList<>();
        StringBuilder texts = new StringBuilder();
        for (Object result : toolResults) {
            collect(result, values, texts, 0);
        }
        String toolText = texts.toString().toLowerCase(Locale.ROOT);
        List<Verification.Flag> flags = new ArrayList<>();
        int checked = 0;
        String withoutDates = withoutGrouping(DATE.matcher(reply).replaceAll(match -> " ".repeat(match.group().length())));
        Matcher matcher = NUMBER.matcher(withoutDates);
        while (matcher.find()) {
            String written = matcher.group().replace("%", "").strip();
            String normalised = written.replace(',', '.');
            boolean percent = matcher.group(1) != null;
            if (ignored(normalised, percent) || isWindow(withoutDates, matcher.end(), normalised)
                    || isConfidenceLevel(withoutDates, matcher.start(), normalised, percent)) {
                continue;
            }
            checked++;
            boolean lossContext = LOSS_CONTEXT.matcher(withoutDates.substring(Math.max(0, matcher.start() - 30), matcher.start())).find();
            if (!matches(Double.parseDouble(normalised), decimals(normalised), lossContext, values)) {
                flags.add(new Verification.Flag(written, passage(withoutDates, matcher.start()),
                        Verification.Reason.NUMBER_NOT_IN_TOOL_RESULTS));
            }
        }
        String lowerReply = reply.toLowerCase(Locale.ROOT);
        for (String provider : PROVIDERS) {
            int at = lowerReply.indexOf(provider);
            if (at >= 0 && !toolText.contains(provider)) {
                flags.add(new Verification.Flag(provider, passage(reply, at), Verification.Reason.SOURCE_NOT_IN_TOOL_RESULTS));
            }
        }
        return new Verification(true, checked, flags);
    }

    private static String withoutGrouping(String text) {
        String spaced = GROUPED.matcher(text).replaceAll("");
        return COMMA_GROUPED.matcher(spaced).replaceAll(match -> match.group().replace(",", ""));
    }

    private static boolean ignored(String number, boolean percent) {
        if (number.contains(".") || percent) {
            return false;
        }
        long value = Math.abs(Long.parseLong(number.length() > 18 ? number.substring(0, 18) : number));
        return value < 10 || value >= 1900 && value <= 2100;
    }

    private static final Pattern WINDOW = Pattern.compile("^\\s*(jours?|j\\b|days?|mois|months?|ans?\\b|years?|semaines?|weeks?)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern LEVEL_CONTEXT = Pattern.compile("(var|cvar|confian|confidence|niveau|level|shortfall)[^\\d]{0,12}$",
            Pattern.CASE_INSENSITIVE);

    private static boolean isWindow(String text, int end, String number) {
        return !number.contains(".") && WINDOW.matcher(text.substring(end, Math.min(text.length(), end + 12))).find();
    }

    private static boolean isConfidenceLevel(String text, int start, String number, boolean percent) {
        return percent && ("95".equals(number) || "99".equals(number))
                && LEVEL_CONTEXT.matcher(text.substring(Math.max(0, start - 24), start)).find();
    }

    /**
     * Magnitudes must match; signs must agree, except that an unsigned figure written after a loss word (loss, fall,
     * drop, perte, baisse...) may quote a negative value.
     */
    private static boolean matches(double written, int decimals, boolean lossContext, List<Double> values) {
        double tolerance = 0.5 * Math.pow(10, -decimals) + 1e-9;
        double target = Math.abs(written);
        for (double value : values) {
            double candidate = Math.abs(value);
            boolean magnitude = near(target, candidate, tolerance) || near(target, candidate * 100, tolerance)
                    || near(target, candidate / 1_000_000, tolerance) || near(target, candidate / 1_000, tolerance);
            if (magnitude && signsAgree(written, value, lossContext, tolerance)) {
                return true;
            }
        }
        return false;
    }

    private static boolean signsAgree(double written, double value, boolean lossContext, double tolerance) {
        if (Math.abs(value) <= tolerance || written == 0) {
            return true;
        }
        if (written < 0) {
            return value < 0;
        }
        return value > 0 || lossContext;
    }

    private static boolean near(double written, double candidate, double tolerance) {
        return Math.abs(written - candidate) <= tolerance;
    }

    private static int decimals(String number) {
        int dot = number.indexOf('.');
        return dot < 0 ? 0 : number.length() - dot - 1;
    }

    private static String passage(String reply, int at) {
        int start = Math.max(0, Math.max(reply.lastIndexOf('.', Math.max(0, at - 1) - 1), reply.lastIndexOf('\n', at)) + 1);
        int end = reply.indexOf('\n', at);
        int sentence = reply.indexOf(". ", at);
        end = end < 0 ? reply.length() : end;
        if (sentence >= 0 && sentence < end) {
            end = sentence + 1;
        }
        String text = reply.substring(Math.min(start, at), end).strip();
        return text.length() > 160 ? text.substring(0, 160) : text;
    }

    private static void collect(Object value, List<Double> values, StringBuilder texts, int depth) {
        if (value == null || depth > MAX_DEPTH || values.size() > MAX_VALUES) {
            return;
        }
        if (value instanceof Number number) {
            values.add(number instanceof BigDecimal decimal ? decimal.doubleValue() : number.doubleValue());
        } else if (value instanceof CharSequence text) {
            texts.append(text).append(' ');
            Matcher matcher = NUMBER.matcher(withoutGrouping(text.toString()));
            while (matcher.find()) {
                values.add(Double.parseDouble(matcher.group().replace("%", "").strip().replace(',', '.')));
            }
        } else if (value instanceof Enum<?> || value instanceof Temporal || value instanceof Boolean) {
            texts.append(value).append(' ');
        } else if (value instanceof Map<?, ?> map) {
            map.forEach((key, item) -> {
                texts.append(key).append(' ');
                collect(item, values, texts, depth + 1);
            });
        } else if (value instanceof Collection<?> collection) {
            collection.forEach(item -> collect(item, values, texts, depth + 1));
        } else if (value instanceof Object[] array) {
            for (Object item : array) {
                collect(item, values, texts, depth + 1);
            }
        } else if (value.getClass().isRecord()) {
            for (RecordComponent component : value.getClass().getRecordComponents()) {
                try {
                    collect(component.getAccessor().invoke(value), values, texts, depth + 1);
                } catch (ReflectiveOperationException unreadable) {
                    texts.append(' ');
                }
            }
        } else {
            collect(value.toString(), values, texts, depth + 1);
        }
    }
}
