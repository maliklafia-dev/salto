package com.amundi.foa.pretrade.domain.order;

import com.amundi.foa.pretrade.domain.model.DomainException;

public class ComplianceNotApprovedException extends DomainException {

    public ComplianceNotApprovedException(String reason) {
        super("No order draft: the reallocation is rejected by pre-trade compliance (" + reason + ")");
    }
}
