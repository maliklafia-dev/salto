package com.amundi.foa.pretrade.infrastructure.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Collects the tool results of one chat request so the UI shows backend figures, not generated text.
 */
public class WidgetCollector {

    private final List<Widget> widgets = Collections.synchronizedList(new ArrayList<>());
    private final boolean recording;

    private WidgetCollector(boolean recording) {
        this.recording = recording;
    }

    public static WidgetCollector recording() {
        return new WidgetCollector(true);
    }

    public static WidgetCollector discarding() {
        return new WidgetCollector(false);
    }

    void add(String type, Object data) {
        if (recording) {
            widgets.add(new Widget(type, data));
        }
    }

    public List<Widget> widgets() {
        synchronized (widgets) {
            return List.copyOf(widgets);
        }
    }
}
