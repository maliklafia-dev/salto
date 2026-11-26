package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.copilot.CapabilityCall;
import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class DirectRoutePerformanceTest {

    private static final int RUNS = 200;

    @Test
    void a_direct_command_adds_less_than_20_ms_at_p95_over_calling_the_tool_itself() {
        DemoWiring wiring = new DemoWiring();
        CopilotToolsFactory factory = new CopilotToolsFactory(wiring.queries, wiring.queries, wiring.preTrade, wiring.preTrade,
                wiring.preTrade, wiring.mandates, wiring.capacity, wiring.scenarios, wiring.views);
        ToolCallbackCapabilityExecutor executor = new ToolCallbackCapabilityExecutor(new CopilotCapabilities(factory));
        CapabilityCall call = new CapabilityCall("get_mandate_cockpit", "{}");
        CopilotTools tools = factory.create(WidgetCollector.discarding());

        long[] direct = measure(() -> executor.execute(call, "AMUNDI-EUR-ISR"));
        long[] baseline = measure(() -> tools.getMandateCockpit("AMUNDI-EUR-ISR", null));

        assertThat((p95(direct) - p95(baseline)) / 1_000_000.0).isLessThan(20.0);
    }

    private static long[] measure(Runnable action) {
        for (int warmup = 0; warmup < 50; warmup++) {
            action.run();
        }
        long[] durations = new long[RUNS];
        for (int run = 0; run < RUNS; run++) {
            long start = System.nanoTime();
            action.run();
            durations[run] = System.nanoTime() - start;
        }
        return durations;
    }

    private static long p95(long[] durations) {
        long[] sorted = durations.clone();
        Arrays.sort(sorted);
        return sorted[(int) Math.ceil(RUNS * 0.95) - 1];
    }
}
