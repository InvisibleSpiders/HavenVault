package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

public final class ServerBankRepository {

    private static final String FIND_BALANCE_SQL = """
        SELECT balance, updated_at
        FROM havenvault_server_bank_ledger
        WHERE ledger_id = 1
        """;

    private static final String UPDATE_BALANCE_SQL = """
        UPDATE havenvault_server_bank_ledger
        SET balance = balance + ?,
            updated_at = CURRENT_TIMESTAMP
        WHERE ledger_id = 1
          AND balance + ? >= 0
        """;

    private static final String INSERT_DEFAULT_LEDGER_SQL = """
        INSERT INTO havenvault_server_bank_ledger (ledger_id, balance)
        SELECT 1, 0.00
        WHERE NOT EXISTS (
            SELECT 1 FROM havenvault_server_bank_ledger WHERE ledger_id = 1
        )
        """;

    private static final String INSERT_TRANSACTION_SQL = """
        INSERT INTO havenvault_server_bank_transactions (
            type, amount, balance_after, player_id, player_name, actor_name, reason
        ) VALUES (?, ?, ?, ?, ?, ?, ?)
        """;

    private static final String FIND_RECENT_TRANSACTIONS_SQL = """
        SELECT id, type, amount, balance_after, player_id, player_name, actor_name, reason, created_at
        FROM havenvault_server_bank_transactions
        ORDER BY created_at DESC, id DESC
        LIMIT ?
        """;

    private static final String FIND_RECENT_PLAYER_CONTRIBUTIONS_SQL = """
        SELECT id, type, amount, balance_after, player_id, player_name, actor_name, reason, created_at
        FROM havenvault_server_bank_transactions
        WHERE type = ?
          AND reason IN ('donation', 'bank-transfer')
        ORDER BY created_at DESC, id DESC
        LIMIT ?
        """;

    private static final String FIND_ALL_TRANSACTIONS_SQL = """
        SELECT id, type, amount, balance_after, player_id, player_name, actor_name, reason, created_at
        FROM havenvault_server_bank_transactions
        ORDER BY id ASC
        """;

    private static final String FIND_TRANSACTION_BY_ID_SQL = """
        SELECT id, type, amount, balance_after, player_id, player_name, actor_name, reason, created_at
        FROM havenvault_server_bank_transactions
        WHERE id = ?
        """;

    private static final String FIND_REFUND_BY_ORIGINAL_SQL = """
        SELECT original_transaction_id, refund_transaction_id, actor_name, reason, created_at
        FROM havenvault_server_bank_refunds
        WHERE original_transaction_id = ?
        """;

    private static final String INSERT_REFUND_SQL = """
        INSERT INTO havenvault_server_bank_refunds (
            original_transaction_id, refund_transaction_id, actor_name, reason
        ) VALUES (?, ?, ?, ?)
        """;

    private final DataSource dataSource;

    public ServerBankRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    public ServerBankBalanceRecord balance() throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            ensureLedgerInConnection(conn);
            return findBalanceInConnection(conn);
        }
    }

    public ServerBankBalanceRecord recordDonation(
        UUID playerId,
        String playerName,
        BigDecimal amount,
        String reason
    ) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(playerName, "playerName");
        validatePositiveAmount(amount);

        return recordTransaction(
            ServerBankTransactionType.PLAYER_DONATION,
            amount,
            Optional.of(playerId),
            Optional.of(playerName),
            Optional.empty(),
            Optional.ofNullable(reason)
        );
    }

    public ServerBankBalanceRecord recordAdminAdjustment(
        BigDecimal amount,
        String actorName,
        String reason
    ) throws SQLException {
        Objects.requireNonNull(actorName, "actorName");
        validateNonZeroAmount(amount);

        return recordTransaction(
            ServerBankTransactionType.ADMIN_ADJUSTMENT,
            amount,
            Optional.empty(),
            Optional.empty(),
            Optional.of(actorName),
            Optional.ofNullable(reason)
        );
    }

    public List<ServerBankTransactionRecord> recentTransactions(int limit) throws SQLException {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        List<ServerBankTransactionRecord> transactions = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_RECENT_TRANSACTIONS_SQL)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    transactions.add(mapTransaction(rs));
                }
            }
        }
        return List.copyOf(transactions);
    }

    public List<ServerBankTransactionRecord> recentPlayerContributions(int limit) throws SQLException {
        if (limit <= 0) {
            throw new IllegalArgumentException("limit must be positive");
        }
        List<ServerBankTransactionRecord> transactions = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_RECENT_PLAYER_CONTRIBUTIONS_SQL)) {
            ps.setString(1, ServerBankTransactionType.PLAYER_DONATION.name());
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    transactions.add(mapTransaction(rs));
                }
            }
        }
        return List.copyOf(transactions);
    }

    public List<ServerBankTransactionRecord> findAllTransactions() throws SQLException {
        List<ServerBankTransactionRecord> transactions = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_ALL_TRANSACTIONS_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                transactions.add(mapTransaction(rs));
            }
        }
        return List.copyOf(transactions);
    }

    public Optional<ServerBankTransactionRecord> findTransaction(long transactionId) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_TRANSACTION_BY_ID_SQL)) {
            ps.setLong(1, transactionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(mapTransaction(rs));
            }
        }
    }

    public Optional<ServerBankRefundRecord> findRefundByOriginalTransactionId(long originalTransactionId)
        throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            return findRefundByOriginalTransactionIdInConnection(conn, originalTransactionId);
        }
    }

    public ServerBankRefundRecord recordRefund(
        ServerBankTransactionRecord original,
        String actorName,
        String reason
    ) throws SQLException {
        Objects.requireNonNull(original, "original");
        Objects.requireNonNull(actorName, "actorName");
        Objects.requireNonNull(reason, "reason");

        ServerBankRefundRecord[] result = {null};
        inTransaction(conn -> {
            if (findRefundByOriginalTransactionIdInConnection(conn, original.id()).isPresent()) {
                throw new IllegalStateException("Transaction is already refunded");
            }
            BigDecimal refundAmount = original.amount().negate();
            applyBalanceDelta(conn, refundAmount);
            ServerBankBalanceRecord balance = findBalanceInConnection(conn);
            long refundTransactionId = insertTransaction(
                conn,
                ServerBankTransactionType.REFUND,
                refundAmount,
                balance.balance(),
                original.playerId(),
                original.playerName(),
                Optional.of(actorName),
                Optional.of(reason)
            );
            insertRefund(conn, original.id(), refundTransactionId, actorName, reason);
            result[0] = findRefundByOriginalTransactionIdInConnection(conn, original.id()).orElseThrow();
        });
        return result[0];
    }

    private ServerBankBalanceRecord recordTransaction(
        ServerBankTransactionType type,
        BigDecimal amount,
        Optional<UUID> playerId,
        Optional<String> playerName,
        Optional<String> actorName,
        Optional<String> reason
    ) throws SQLException {
        ServerBankBalanceRecord[] result = {null};
        inTransaction(conn -> {
            ensureLedgerInConnection(conn);
            applyBalanceDelta(conn, amount);
            ServerBankBalanceRecord balance = findBalanceInConnection(conn);
            insertTransaction(conn, type, amount, balance.balance(), playerId, playerName, actorName, reason);
            result[0] = balance;
        });
        return result[0];
    }

    private static void validatePositiveAmount(BigDecimal amount) {
        validateNonZeroAmount(amount);
        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
    }

    private static void validateNonZeroAmount(BigDecimal amount) {
        Objects.requireNonNull(amount, "amount");
        if (amount.compareTo(BigDecimal.ZERO) == 0) {
            throw new IllegalArgumentException("amount must be nonzero");
        }
    }

    private static void applyBalanceDelta(Connection conn, BigDecimal amount) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(UPDATE_BALANCE_SQL)) {
            ps.setBigDecimal(1, amount);
            ps.setBigDecimal(2, amount);
            int updated = ps.executeUpdate();
            if (updated == 0) {
                throw new IllegalStateException("Insufficient server-bank balance");
            }
        }
    }

    private static long insertTransaction(
        Connection conn,
        ServerBankTransactionType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        Optional<UUID> playerId,
        Optional<String> playerName,
        Optional<String> actorName,
        Optional<String> reason
    ) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_TRANSACTION_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, type.name());
            ps.setBigDecimal(2, amount);
            ps.setBigDecimal(3, balanceAfter);
            ps.setString(4, playerId.map(UUID::toString).orElse(null));
            ps.setString(5, playerName.orElse(null));
            ps.setString(6, actorName.orElse(null));
            ps.setString(7, reason.orElse(null));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Failed to read server-bank transaction id");
                }
                return keys.getLong(1);
            }
        }
    }

    private static void insertRefund(
        Connection conn,
        long originalTransactionId,
        long refundTransactionId,
        String actorName,
        String reason
    ) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_REFUND_SQL)) {
            ps.setLong(1, originalTransactionId);
            ps.setLong(2, refundTransactionId);
            ps.setString(3, actorName);
            ps.setString(4, reason);
            ps.executeUpdate();
        }
    }

    private static void ensureLedgerInConnection(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_DEFAULT_LEDGER_SQL)) {
            ps.executeUpdate();
        }
    }

    private static ServerBankBalanceRecord findBalanceInConnection(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_BALANCE_SQL);
             ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) {
                throw new SQLException("Server-bank ledger row missing");
            }
            return mapBalance(rs);
        }
    }

    private void inTransaction(TransactionWork work) throws SQLException {
        try (Connection conn = dataSource.getConnection()) {
            boolean original = conn.getAutoCommit();
            try {
                conn.setAutoCommit(false);
                work.execute(conn);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                try { conn.rollback(); } catch (SQLException re) { e.addSuppressed(re); }
                throw e;
            } finally {
                conn.setAutoCommit(original);
            }
        }
    }

    private static ServerBankBalanceRecord mapBalance(ResultSet rs) throws SQLException {
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        return new ServerBankBalanceRecord(
            rs.getBigDecimal("balance"),
            updatedAt.toInstant()
        );
    }

    private static ServerBankTransactionRecord mapTransaction(ResultSet rs) throws SQLException {
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new ServerBankTransactionRecord(
            rs.getLong("id"),
            ServerBankTransactionType.valueOf(rs.getString("type")),
            rs.getBigDecimal("amount"),
            rs.getBigDecimal("balance_after"),
            Optional.ofNullable(rs.getString("player_id")).map(UUID::fromString),
            Optional.ofNullable(rs.getString("player_name")),
            Optional.ofNullable(rs.getString("actor_name")),
            Optional.ofNullable(rs.getString("reason")),
            createdAt.toInstant()
        );
    }

    private static Optional<ServerBankRefundRecord> findRefundByOriginalTransactionIdInConnection(
        Connection conn,
        long originalTransactionId
    ) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_REFUND_BY_ORIGINAL_SQL)) {
            ps.setLong(1, originalTransactionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(mapRefund(rs));
            }
        }
    }

    private static ServerBankRefundRecord mapRefund(ResultSet rs) throws SQLException {
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new ServerBankRefundRecord(
            rs.getLong("original_transaction_id"),
            rs.getLong("refund_transaction_id"),
            rs.getString("actor_name"),
            rs.getString("reason"),
            createdAt.toInstant()
        );
    }

    @FunctionalInterface
    private interface TransactionWork {
        void execute(Connection connection) throws SQLException;
    }
}
