package com.amundi.foa.pretrade.domain.audit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

final class AuditHasher {

    private static final char SEPARATOR = '\u001f';

    private AuditHasher() {
    }

    static String hash(String previousHash, AuditEntry.Draft draft) {
        return hash(previousHash, draft.at().toString(), draft.action(), draft.portfolioId(), draft.verdict(),
                draft.sandbox(), draft.summary(), draft.detail());
    }

    static String hash(String previousHash, String at, AuditAction action, String portfolioId, String verdict,
                       boolean sandbox, String summary, String detail) {
        String content = String.join(String.valueOf(SEPARATOR), previousHash, at, action.name(), portfolioId, verdict,
                String.valueOf(sandbox), summary, detail);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is part of every Java runtime", impossible);
        }
    }
}
