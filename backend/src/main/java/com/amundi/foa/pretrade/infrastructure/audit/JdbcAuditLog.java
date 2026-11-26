package com.amundi.foa.pretrade.infrastructure.audit;

import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.audit.AuditEntry;
import com.amundi.foa.pretrade.domain.audit.AuditFilter;
import com.amundi.foa.pretrade.domain.audit.AuditIntegrity;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.sql.DataSource;

/**
 * JDBC adapter of the journal. The application is the only writer, so the chain is extended under a lock.
 */
public class JdbcAuditLog implements AuditLog {

    private static final String CREATE_TABLE = """
            CREATE TABLE IF NOT EXISTS AUDIT_ENTRY (
                SEQ BIGINT AUTO_INCREMENT PRIMARY KEY,
                RECORDED_AT VARCHAR(40) NOT NULL,
                ACTION VARCHAR(40) NOT NULL,
                PORTFOLIO_ID VARCHAR(64) NOT NULL,
                VERDICT VARCHAR(40) NOT NULL,
                SANDBOX BOOLEAN NOT NULL,
                SUMMARY VARCHAR(500) NOT NULL,
                DETAIL VARCHAR(2000) NOT NULL,
                PREVIOUS_HASH VARCHAR(64) NOT NULL,
                HASH VARCHAR(64) NOT NULL)""";
    private static final String COLUMNS = "SEQ, RECORDED_AT, ACTION, PORTFOLIO_ID, VERDICT, SANDBOX, SUMMARY, DETAIL, PREVIOUS_HASH, HASH";

    private final DataSource dataSource;
    private final int retention;

    public JdbcAuditLog(DataSource dataSource, int retention) {
        this.dataSource = dataSource;
        this.retention = retention;
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(CREATE_TABLE);
        } catch (SQLException failure) {
            throw new IllegalStateException("Audit table could not be prepared", failure);
        }
    }

    @Override
    public synchronized AuditEntry append(AuditEntry.Draft draft) {
        try (Connection connection = dataSource.getConnection()) {
            String previous = lastHash(connection);
            long sequence = insert(connection, AuditEntry.chain(0, draft, previous));
            purge(connection);
            return AuditEntry.chain(sequence, draft, previous);
        } catch (SQLException failure) {
            throw new IllegalStateException("Audit entry could not be stored", failure);
        }
    }

    @Override
    public List<AuditEntry> recent(AuditFilter filter) {
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM AUDIT_ENTRY WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();
        if (filter.portfolioId() != null) {
            sql.append(" AND PORTFOLIO_ID = ?");
            parameters.add(filter.portfolioId());
        }
        if (filter.action() != null) {
            sql.append(" AND ACTION = ?");
            parameters.add(filter.action().name());
        }
        sql.append(" ORDER BY SEQ DESC LIMIT ?");
        parameters.add(filter.limit());
        try (Connection connection = dataSource.getConnection(); PreparedStatement statement = connection.prepareStatement(sql.toString())) {
            for (int index = 0; index < parameters.size(); index++) {
                statement.setObject(index + 1, parameters.get(index));
            }
            return read(statement);
        } catch (SQLException failure) {
            throw new IllegalStateException("Audit entries could not be read", failure);
        }
    }

    @Override
    public AuditIntegrity verify() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT " + COLUMNS + " FROM AUDIT_ENTRY ORDER BY SEQ DESC")) {
            List<AuditEntry> newestFirst = read(statement);
            Collections.reverse(newestFirst);
            return ChainVerifier.verify(newestFirst);
        } catch (SQLException failure) {
            throw new IllegalStateException("Audit entries could not be verified", failure);
        }
    }

    @Override
    public String storage() {
        return "h2";
    }

    private static String lastHash(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT HASH FROM AUDIT_ENTRY ORDER BY SEQ DESC LIMIT 1")) {
            return rows.next() ? rows.getString(1) : AuditEntry.GENESIS_HASH;
        }
    }

    private static long insert(Connection connection, AuditEntry entry) throws SQLException {
        String sql = "INSERT INTO AUDIT_ENTRY (RECORDED_AT, ACTION, PORTFOLIO_ID, VERDICT, SANDBOX, SUMMARY, DETAIL, PREVIOUS_HASH, HASH)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, entry.at().toString());
            statement.setString(2, entry.action().name());
            statement.setString(3, entry.portfolioId());
            statement.setString(4, entry.verdict());
            statement.setBoolean(5, entry.sandbox());
            statement.setString(6, entry.summary());
            statement.setString(7, entry.detail());
            statement.setString(8, entry.previousHash());
            statement.setString(9, entry.hash());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private void purge(Connection connection) throws SQLException {
        String sql = "DELETE FROM AUDIT_ENTRY WHERE SEQ <= (SELECT MAX(SEQ) FROM AUDIT_ENTRY) - ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, retention);
            statement.executeUpdate();
        }
    }

    private static List<AuditEntry> read(PreparedStatement statement) throws SQLException {
        List<AuditEntry> entries = new ArrayList<>();
        try (ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                entries.add(new AuditEntry(rows.getLong("SEQ"), Instant.parse(rows.getString("RECORDED_AT")),
                        AuditAction.valueOf(rows.getString("ACTION")), rows.getString("PORTFOLIO_ID"), rows.getString("VERDICT"),
                        rows.getBoolean("SANDBOX"), rows.getString("SUMMARY"), rows.getString("DETAIL"),
                        rows.getString("PREVIOUS_HASH"), rows.getString("HASH")));
            }
        }
        return entries;
    }
}
