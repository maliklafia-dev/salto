package com.amundi.foa.pretrade.domain.opinion;

import java.util.List;

public record OpinionVerification(boolean performed, int checkedNumbers, List<String> flags) {
    public OpinionVerification {
        flags = List.copyOf(flags);
    }
}
