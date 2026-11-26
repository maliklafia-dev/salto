package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Weight;

/**
 * Look-through weight of an issuer against the issuer limit. The amount is the headroom times total assets.
 */
public record IssuerHeadroom(String issuer, Weight weight, Weight limit, Weight headroom, Money headroomAmount) {
}
