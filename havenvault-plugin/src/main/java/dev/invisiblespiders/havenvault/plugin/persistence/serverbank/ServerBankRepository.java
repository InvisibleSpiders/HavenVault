package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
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

    private static final String INSERT_VOTE_SQL = """
        INSERT INTO havenvault_server_bank_votes (
            event_id, display_name, summary, cost, reroll_cost, reroll_allowed, event_snapshot, closes_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """;

    private static final String FIND_VOTE_BY_ID_SQL = """
        SELECT id, event_id, display_name, summary, cost, reroll_cost, reroll_allowed, status,
               event_snapshot, created_at, closes_at
        FROM havenvault_server_bank_votes
        WHERE id = ?
        """;

    private static final String FIND_ACTIVE_VOTE_SQL = """
        SELECT id, event_id, display_name, summary, cost, reroll_cost, reroll_allowed, status,
               event_snapshot, created_at, closes_at
        FROM havenvault_server_bank_votes
        WHERE status = 'ACTIVE'
        ORDER BY id DESC
        LIMIT 1
        """;

    private static final String INSERT_BALLOT_SQL = """
        INSERT INTO havenvault_server_bank_ballots (
            vote_id, player_id, player_name, choice
        ) VALUES (?, ?, ?, ?)
        """;

    private static final String FIND_BALLOT_SQL = """
        SELECT vote_id, player_id, player_name, choice, created_at
        FROM havenvault_server_bank_ballots
        WHERE vote_id = ? AND player_id = ?
        """;

    private static final String RESOLVE_VOTE_SQL = """
        UPDATE havenvault_server_bank_votes
        SET status = ?
        WHERE id = ? AND status = 'ACTIVE'
        """;

    private static final String INSERT_VOTE_RESULT_SQL = """
        INSERT INTO havenvault_server_bank_vote_results (
            vote_id, outcome, yes_votes, no_votes, reroll_votes, reason
        ) VALUES (?, ?, ?, ?, ?, ?)
        """;

    private static final String FIND_VOTE_RESULT_SQL = """
        SELECT vote_id, outcome, yes_votes, no_votes, reroll_votes, reason, resolved_at
        FROM havenvault_server_bank_vote_results
        WHERE vote_id = ?
        """;

    private static final String INSERT_EVENT_EXECUTION_SQL = """
        INSERT INTO havenvault_server_bank_event_executions (
            vote_id, event_id, action_type, status, details
        ) VALUES (?, ?, ?, ?, ?)
        """;

    private static final String FIND_EVENT_EXECUTION_SQL = """
        SELECT id, vote_id, event_id, action_type, status, details, created_at
        FROM havenvault_server_bank_event_executions
        WHERE id = ?
        """;

    private static final String INSERT_QUEUED_REWARD_SQL = """
        INSERT INTO havenvault_server_bank_reward_queue (
            vote_id, event_id, player_id, player_name, reward_type, payload, expires_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?)
        """;

    private static final String FIND_QUEUED_REWARD_SQL = """
        SELECT id, vote_id, event_id, player_id, player_name, reward_type, payload, status,
               created_at, expires_at, claimed_at, expired_at
        FROM havenvault_server_bank_reward_queue
        WHERE id = ?
        """;

    private static final String CLAIM_QUEUED_REWARD_SQL = """
        UPDATE havenvault_server_bank_reward_queue
        SET status = 'CLAIMED', claimed_at = ?
        WHERE id = ? AND status = 'QUEUED'
        """;

    private static final String EXPIRE_QUEUED_REWARDS_SQL = """
        UPDATE havenvault_server_bank_reward_queue
        SET status = 'EXPIRED', expired_at = ?
        WHERE status = 'QUEUED' AND expires_at <= ?
        """;

    private static final String INSERT_INTEREST_BOOST_SQL = """
        INSERT INTO havenvault_server_bank_interest_boosts (
            vote_id, display_name, rate, starts_at, expires_at
        ) VALUES (?, ?, ?, ?, ?)
        """;

    private static final String FIND_INTEREST_BOOST_SQL = """
        SELECT id, vote_id, display_name, rate, starts_at, expires_at, created_at
        FROM havenvault_server_bank_interest_boosts
        WHERE id = ?
        """;

    private static final String FIND_ACTIVE_INTEREST_BOOSTS_SQL = """
        SELECT id, vote_id, display_name, rate, starts_at, expires_at, created_at
        FROM havenvault_server_bank_interest_boosts
        WHERE starts_at <= ? AND expires_at > ?
        ORDER BY id ASC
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

    public ServerBankVoteRecord createVote(
        String eventId,
        String displayName,
        String summary,
        BigDecimal cost,
        Optional<BigDecimal> rerollCost,
        boolean rerollAllowed,
        Instant closesAt,
        String eventSnapshot
    ) throws SQLException {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(summary, "summary");
        validatePositiveAmount(cost);
        Objects.requireNonNull(rerollCost, "rerollCost").ifPresent(ServerBankRepository::validatePositiveAmount);
        Objects.requireNonNull(closesAt, "closesAt");
        Objects.requireNonNull(eventSnapshot, "eventSnapshot");

        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT_VOTE_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, eventId);
            ps.setString(2, displayName);
            ps.setString(3, summary);
            ps.setBigDecimal(4, cost);
            ps.setBigDecimal(5, rerollCost.orElse(null));
            ps.setBoolean(6, rerollAllowed);
            ps.setString(7, eventSnapshot);
            ps.setTimestamp(8, Timestamp.from(closesAt));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Failed to read server-bank vote id");
                return findVoteByIdInConnection(conn, keys.getLong(1)).orElseThrow();
            }
        }
    }

    public Optional<ServerBankVoteRecord> findActiveVote() throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_ACTIVE_VOTE_SQL);
             ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) return Optional.empty();
            return Optional.of(mapVote(rs));
        }
    }

    public ServerBankBallotRecord recordBallot(
        long voteId,
        UUID playerId,
        String playerName,
        String choice
    ) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(playerName, "playerName");
        Objects.requireNonNull(choice, "choice");
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT_BALLOT_SQL)) {
            ps.setLong(1, voteId);
            ps.setString(2, playerId.toString());
            ps.setString(3, playerName);
            ps.setString(4, choice);
            ps.executeUpdate();
            return findBallotInConnection(conn, voteId, playerId).orElseThrow();
        }
    }

    public ServerBankVoteResultRecord resolveVote(
        long voteId,
        String outcome,
        int yesVotes,
        int noVotes,
        int rerollVotes,
        String reason
    ) throws SQLException {
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(reason, "reason");
        inTransaction(conn -> {
            try (PreparedStatement update = conn.prepareStatement(RESOLVE_VOTE_SQL)) {
                update.setString(1, outcome);
                update.setLong(2, voteId);
                int changed = update.executeUpdate();
                if (changed == 0) throw new IllegalStateException("Vote is not active: " + voteId);
            }
            try (PreparedStatement insert = conn.prepareStatement(INSERT_VOTE_RESULT_SQL)) {
                insert.setLong(1, voteId);
                insert.setString(2, outcome);
                insert.setInt(3, yesVotes);
                insert.setInt(4, noVotes);
                insert.setInt(5, rerollVotes);
                insert.setString(6, reason);
                insert.executeUpdate();
            }
        });
        try (Connection conn = dataSource.getConnection()) {
            return findVoteResultInConnection(conn, voteId).orElseThrow();
        }
    }

    public ServerBankEventExecutionRecord recordEventExecution(
        long voteId,
        String eventId,
        String actionType,
        String status,
        String details
    ) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT_EVENT_EXECUTION_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, voteId);
            ps.setString(2, eventId);
            ps.setString(3, actionType);
            ps.setString(4, status);
            ps.setString(5, details);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Failed to read server-bank event execution id");
                return findEventExecutionInConnection(conn, keys.getLong(1)).orElseThrow();
            }
        }
    }

    public ServerBankQueuedRewardRecord queueReward(
        long voteId,
        String eventId,
        UUID playerId,
        String playerName,
        String rewardType,
        String payload,
        Instant expiresAt
    ) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT_QUEUED_REWARD_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, voteId);
            ps.setString(2, eventId);
            ps.setString(3, playerId.toString());
            ps.setString(4, playerName);
            ps.setString(5, rewardType);
            ps.setString(6, payload);
            ps.setTimestamp(7, Timestamp.from(expiresAt));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Failed to read server-bank queued reward id");
                return findQueuedRewardInConnection(conn, keys.getLong(1)).orElseThrow();
            }
        }
    }

    public boolean claimQueuedReward(long rewardId, Instant claimedAt) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(CLAIM_QUEUED_REWARD_SQL)) {
            ps.setTimestamp(1, Timestamp.from(claimedAt));
            ps.setLong(2, rewardId);
            return ps.executeUpdate() > 0;
        }
    }

    public int expireQueuedRewards(Instant now) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(EXPIRE_QUEUED_REWARDS_SQL)) {
            Timestamp timestamp = Timestamp.from(now);
            ps.setTimestamp(1, timestamp);
            ps.setTimestamp(2, timestamp);
            return ps.executeUpdate();
        }
    }

    public ServerBankInterestBoostRecord recordInterestBoost(
        long voteId,
        String displayName,
        BigDecimal rate,
        Instant startsAt,
        Instant expiresAt
    ) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT_INTEREST_BOOST_SQL, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, voteId);
            ps.setString(2, displayName);
            ps.setBigDecimal(3, rate);
            ps.setTimestamp(4, Timestamp.from(startsAt));
            ps.setTimestamp(5, Timestamp.from(expiresAt));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Failed to read server-bank interest boost id");
                return findInterestBoostInConnection(conn, keys.getLong(1)).orElseThrow();
            }
        }
    }

    public List<ServerBankInterestBoostRecord> activeInterestBoosts(Instant now) throws SQLException {
        List<ServerBankInterestBoostRecord> boosts = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_ACTIVE_INTEREST_BOOSTS_SQL)) {
            Timestamp timestamp = Timestamp.from(now);
            ps.setTimestamp(1, timestamp);
            ps.setTimestamp(2, timestamp);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) boosts.add(mapInterestBoost(rs));
            }
        }
        return List.copyOf(boosts);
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

    private static Optional<ServerBankVoteRecord> findVoteByIdInConnection(Connection conn, long voteId)
        throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_VOTE_BY_ID_SQL)) {
            ps.setLong(1, voteId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(mapVote(rs));
            }
        }
    }

    private static Optional<ServerBankBallotRecord> findBallotInConnection(
        Connection conn,
        long voteId,
        UUID playerId
    ) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_BALLOT_SQL)) {
            ps.setLong(1, voteId);
            ps.setString(2, playerId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(mapBallot(rs));
            }
        }
    }

    private static Optional<ServerBankVoteResultRecord> findVoteResultInConnection(Connection conn, long voteId)
        throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_VOTE_RESULT_SQL)) {
            ps.setLong(1, voteId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(mapVoteResult(rs));
            }
        }
    }

    private static Optional<ServerBankEventExecutionRecord> findEventExecutionInConnection(Connection conn, long id)
        throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_EVENT_EXECUTION_SQL)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(mapEventExecution(rs));
            }
        }
    }

    private static Optional<ServerBankQueuedRewardRecord> findQueuedRewardInConnection(Connection conn, long id)
        throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_QUEUED_REWARD_SQL)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(mapQueuedReward(rs));
            }
        }
    }

    private static Optional<ServerBankInterestBoostRecord> findInterestBoostInConnection(Connection conn, long id)
        throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_INTEREST_BOOST_SQL)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(mapInterestBoost(rs));
            }
        }
    }

    private static ServerBankVoteRecord mapVote(ResultSet rs) throws SQLException {
        return new ServerBankVoteRecord(
            rs.getLong("id"),
            rs.getString("event_id"),
            rs.getString("display_name"),
            rs.getString("summary"),
            rs.getBigDecimal("cost"),
            Optional.ofNullable(rs.getBigDecimal("reroll_cost")),
            rs.getBoolean("reroll_allowed"),
            rs.getString("status"),
            rs.getString("event_snapshot"),
            instant(rs, "created_at"),
            instant(rs, "closes_at")
        );
    }

    private static ServerBankBallotRecord mapBallot(ResultSet rs) throws SQLException {
        return new ServerBankBallotRecord(
            rs.getLong("vote_id"),
            UUID.fromString(rs.getString("player_id")),
            rs.getString("player_name"),
            rs.getString("choice"),
            instant(rs, "created_at")
        );
    }

    private static ServerBankVoteResultRecord mapVoteResult(ResultSet rs) throws SQLException {
        return new ServerBankVoteResultRecord(
            rs.getLong("vote_id"),
            rs.getString("outcome"),
            rs.getInt("yes_votes"),
            rs.getInt("no_votes"),
            rs.getInt("reroll_votes"),
            rs.getString("reason"),
            instant(rs, "resolved_at")
        );
    }

    private static ServerBankEventExecutionRecord mapEventExecution(ResultSet rs) throws SQLException {
        return new ServerBankEventExecutionRecord(
            rs.getLong("id"),
            rs.getLong("vote_id"),
            rs.getString("event_id"),
            rs.getString("action_type"),
            rs.getString("status"),
            rs.getString("details"),
            instant(rs, "created_at")
        );
    }

    private static ServerBankQueuedRewardRecord mapQueuedReward(ResultSet rs) throws SQLException {
        return new ServerBankQueuedRewardRecord(
            rs.getLong("id"),
            rs.getLong("vote_id"),
            rs.getString("event_id"),
            UUID.fromString(rs.getString("player_id")),
            rs.getString("player_name"),
            rs.getString("reward_type"),
            rs.getString("payload"),
            rs.getString("status"),
            instant(rs, "created_at"),
            instant(rs, "expires_at"),
            optionalInstant(rs, "claimed_at"),
            optionalInstant(rs, "expired_at")
        );
    }

    private static ServerBankInterestBoostRecord mapInterestBoost(ResultSet rs) throws SQLException {
        return new ServerBankInterestBoostRecord(
            rs.getLong("id"),
            rs.getLong("vote_id"),
            rs.getString("display_name"),
            rs.getBigDecimal("rate"),
            instant(rs, "starts_at"),
            instant(rs, "expires_at"),
            instant(rs, "created_at")
        );
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getTimestamp(column).toInstant();
    }

    private static Optional<Instant> optionalInstant(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? Optional.empty() : Optional.of(timestamp.toInstant());
    }

    @FunctionalInterface
    private interface TransactionWork {
        void execute(Connection connection) throws SQLException;
    }
}
