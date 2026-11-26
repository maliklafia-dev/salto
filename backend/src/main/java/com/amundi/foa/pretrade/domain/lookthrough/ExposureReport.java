package com.amundi.foa.pretrade.domain.lookthrough;

import com.amundi.foa.pretrade.domain.model.Weight;
import java.util.List;

public record ExposureReport(
        ExposureType type,
        String value,
        Weight total,
        Weight direct,
        Weight lookThrough,
        List<LookThroughLine> contributions) {

    public ExposureReport {
        contributions = List.copyOf(contributions);
    }
}
