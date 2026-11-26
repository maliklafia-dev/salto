package com.amundi.foa.pretrade.domain.simulation;

import com.amundi.foa.pretrade.domain.model.Instrument;
import java.math.BigDecimal;

public interface RiskModel {

    BigDecimal covariance(Instrument first, Instrument second);
}
