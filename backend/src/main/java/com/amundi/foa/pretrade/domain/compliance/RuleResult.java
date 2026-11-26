package com.amundi.foa.pretrade.domain.compliance;

public record RuleResult(String code, String description, boolean passed, String justification) {
}
