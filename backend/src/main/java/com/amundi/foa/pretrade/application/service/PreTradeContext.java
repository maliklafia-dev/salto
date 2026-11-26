package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.Portfolio;

record PreTradeContext(Portfolio portfolio, Benchmark benchmark, Mandate mandate) {
}
