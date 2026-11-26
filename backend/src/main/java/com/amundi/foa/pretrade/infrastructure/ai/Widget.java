package com.amundi.foa.pretrade.infrastructure.ai;

/**
 * A tool result rendered by the UI. {@code type} tells the UI which widget to draw.
 */
public record Widget(String type, Object data) {
}
