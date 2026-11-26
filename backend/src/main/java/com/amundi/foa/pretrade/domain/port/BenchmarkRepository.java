package com.amundi.foa.pretrade.domain.port;

import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.BenchmarkId;
import java.util.Optional;

public interface BenchmarkRepository {

    Optional<Benchmark> findById(BenchmarkId id);
}
