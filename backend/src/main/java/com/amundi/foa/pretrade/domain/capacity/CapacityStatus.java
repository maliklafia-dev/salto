package com.amundi.foa.pretrade.domain.capacity;

/**
 * Outcome of the maximum compliant size search.
 */
public enum CapacityStatus {
    /** The requested orders are approved; the result reports how far they could go. */
    WITHIN_MANDATE,
    /** The requested orders are rejected but a smaller size is approved. */
    REDUCED,
    /** No non-zero size of these orders is approved. */
    NONE
}
