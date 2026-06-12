package dev.invisiblespiders.havenvault.plugin.persistence.bank;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

public final class BankAccountRepository {

    private static final String FIND_ACCOUNT_SQL = """
        SELECT player_id, balance, balance_cap, streak_days, rate_modifier, last_accrual_date
        FROM havenvault_bank_accounts
        WHERE player_id = ?
        """;

    private static final String INSERT_DEFAULT_ACCOUNT_SQL = """
        INSERT INTO havenvault_bank_accounts (player_id)
        SELECT ?
        WHERE NOT EXISTS (
            SELECT 1 FROM havenvault_bank_accounts WHERE player_id = ?
        )
        """;

    private static final String UPDATE_BALANCE_SQL = """
        UPDATE havenvault_bank_accounts
        SET balance = balance + ?,
            updated_at = CURRENT_TIMESTAMP
        WHERE player_id = ?
        """;

    private static final String UPDATE_ACCRUAL_SQL = """
        UPDATE havenvault_bank_accounts
        SET balance        = balance + ?,
            streak_days    = ?,
            rate_modifier  = ?,
            last_accrual_date = ?,
            updated_at     = CURRENT_TIMESTAMP
        WHERE player_id = ?
        """;

    private static final String UPDATE_BALANCE_CAP_SQL = """
        UPDATE havenvault_bank_accounts
        SET balance_cap    = ?,
            updated_at     = CURRENT_TIMESTAMP
        WHERE player_id = ?
        """;

    private static final String INCREASE_BALANCE_CAP_SQL = """
        UPDATE havenvault_bank_accounts
        SET balance_cap = balance_cap + ?,
            updated_at  = CURRENT_TIMESTAMP
        WHERE player_id = ?
        """;

    private static final String INSERT_UPGRADE_SQL = """
        INSERT INTO havenvault_bank_upgrades (player_id, upgrade_id)
        SELECT ?, ?
        WHERE NOT EXISTS (
            SELECT 1 FROM havenvault_bank_upgrades
            WHERE player_id = ? AND upgrade_id = ?
        )
        """;

    private static final String FIND_UPGRADES_SQL = """
        SELECT upgrade_id FROM havenvault_bank_upgrades
        WHERE player_id = ?
        ORDER BY purchased_at
        """;

    private static final String FIND_ALL_ACCOUNTS_SQL = """
        SELECT player_id, balance, balance_cap, streak_days, rate_modifier, last_accrual_date
        FROM havenvault_bank_accounts
        ORDER BY player_id
        """;

    private static final String FIND_ALL_UPGRADES_SQL = """
        SELECT player_id, upgrade_id, purchased_at
        FROM havenvault_bank_upgrades
        ORDER BY player_id, purchased_at, upgrade_id
        """;

    private final DataSource dataSource;

    public BankAccountRepository(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource");
    }

    public Optional<BankAccountRecord> findAccount(UUID playerId) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_ACCOUNT_SQL)) {
            ps.setString(1, playerId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapAccount(rs)) : Optional.empty();
            }
        }
    }

    public BankAccountRecord getOrCreate(UUID playerId) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        try (Connection conn = dataSource.getConnection()) {
            return getOrCreateInConnection(conn, playerId);
        }
    }

    /**
     * Adds amount to bank balance. Does NOT touch the economy wallet — the caller
     * is responsible for withdrawing from the wallet before calling this.
     * Throws BankCapExceededException if the deposit would exceed the balance cap.
     */
    public BankAccountRecord applyDeposit(UUID playerId, BigDecimal amount) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(amount, "amount");
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        BankAccountRecord[] result = {null};
        inTransaction(conn -> {
            BankAccountRecord acc = getOrCreateInConnection(conn, playerId);
            BigDecimal headroom = acc.balanceCap().subtract(acc.balance());
            if (headroom.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BankCapExceededException(acc.balanceCap());
            }
            BigDecimal actual = amount.min(headroom);
            try (PreparedStatement ps = conn.prepareStatement(UPDATE_BALANCE_SQL)) {
                ps.setBigDecimal(1, actual);
                ps.setString(2, playerId.toString());
                ps.executeUpdate();
            }
            result[0] = findAccountInConnection(conn, playerId).orElseThrow();
        });
        return result[0];
    }

    /**
     * Deducts amount from bank balance. Does NOT touch the economy wallet — the caller
     * is responsible for depositing to the wallet after calling this.
     * Throws InsufficientBankBalanceException if balance is insufficient.
     */
    public BankAccountRecord applyWithdrawal(UUID playerId, BigDecimal amount) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(amount, "amount");
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        BankAccountRecord[] result = {null};
        inTransaction(conn -> {
            BankAccountRecord acc = getOrCreateInConnection(conn, playerId);
            if (acc.balance().compareTo(amount) < 0) {
                throw new InsufficientBankBalanceException(acc.balance());
            }
            try (PreparedStatement ps = conn.prepareStatement(UPDATE_BALANCE_SQL)) {
                ps.setBigDecimal(1, amount.negate());
                ps.setString(2, playerId.toString());
                ps.executeUpdate();
            }
            result[0] = findAccountInConnection(conn, playerId).orElseThrow();
        });
        return result[0];
    }

    /**
     * Atomically applies an interest accrual: adds interest to balance, updates streak,
     * rate modifier, and last accrual date.
     */
    public BankAccountRecord applyAccrual(
        UUID playerId,
        BigDecimal interest,
        int newStreakDays,
        BigDecimal newRateModifier,
        LocalDate accrualDate
    ) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(interest, "interest");
        Objects.requireNonNull(newRateModifier, "newRateModifier");
        Objects.requireNonNull(accrualDate, "accrualDate");
        BankAccountRecord[] result = {null};
        inTransaction(conn -> {
            getOrCreateInConnection(conn, playerId);
            try (PreparedStatement ps = conn.prepareStatement(UPDATE_ACCRUAL_SQL)) {
                ps.setBigDecimal(1, interest);
                ps.setInt(2, newStreakDays);
                ps.setBigDecimal(3, newRateModifier);
                ps.setDate(4, Date.valueOf(accrualDate));
                ps.setString(5, playerId.toString());
                ps.executeUpdate();
            }
            result[0] = findAccountInConnection(conn, playerId).orElseThrow();
        });
        return result[0];
    }

    public BankAccountRecord setBalanceCap(UUID playerId, BigDecimal newCap) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(newCap, "newCap");
        if (newCap.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("newCap must be non-negative");
        }
        BankAccountRecord[] result = {null};
        inTransaction(conn -> {
            getOrCreateInConnection(conn, playerId);
            try (PreparedStatement ps = conn.prepareStatement(UPDATE_BALANCE_CAP_SQL)) {
                ps.setBigDecimal(1, newCap);
                ps.setString(2, playerId.toString());
                ps.executeUpdate();
            }
            result[0] = findAccountInConnection(conn, playerId).orElseThrow();
        });
        return result[0];
    }

    public BankAccountRecord increaseBankCap(UUID playerId, BigDecimal delta) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(delta, "delta");
        BankAccountRecord[] result = {null};
        inTransaction(conn -> {
            getOrCreateInConnection(conn, playerId);
            try (PreparedStatement ps = conn.prepareStatement(INCREASE_BALANCE_CAP_SQL)) {
                ps.setBigDecimal(1, delta);
                ps.setString(2, playerId.toString());
                ps.executeUpdate();
            }
            result[0] = findAccountInConnection(conn, playerId).orElseThrow();
        });
        return result[0];
    }

    public void recordUpgrade(UUID playerId, String upgradeId) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(upgradeId, "upgradeId");
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT_UPGRADE_SQL)) {
            ps.setString(1, playerId.toString());
            ps.setString(2, upgradeId);
            ps.setString(3, playerId.toString());
            ps.setString(4, upgradeId);
            ps.executeUpdate();
        }
    }

    public List<String> findPurchasedUpgrades(UUID playerId) throws SQLException {
        Objects.requireNonNull(playerId, "playerId");
        List<String> ids = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_UPGRADES_SQL)) {
            ps.setString(1, playerId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) ids.add(rs.getString("upgrade_id"));
            }
        }
        return List.copyOf(ids);
    }

    public List<BankAccountRecord> findAllAccounts() throws SQLException {
        List<BankAccountRecord> accounts = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_ALL_ACCOUNTS_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                accounts.add(mapAccount(rs));
            }
        }
        return List.copyOf(accounts);
    }

    public List<PurchasedUpgradeRecord> findAllPurchasedUpgrades() throws SQLException {
        List<PurchasedUpgradeRecord> upgrades = new ArrayList<>();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_ALL_UPGRADES_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                upgrades.add(mapPurchasedUpgrade(rs));
            }
        }
        return List.copyOf(upgrades);
    }

    private BankAccountRecord getOrCreateInConnection(Connection conn, UUID playerId)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_DEFAULT_ACCOUNT_SQL)) {
            ps.setString(1, playerId.toString());
            ps.setString(2, playerId.toString());
            ps.executeUpdate();
        }
        return findAccountInConnection(conn, playerId).orElseThrow(
            () -> new SQLException("Bank account row missing after insert for " + playerId));
    }

    private Optional<BankAccountRecord> findAccountInConnection(Connection conn, UUID playerId)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_ACCOUNT_SQL)) {
            ps.setString(1, playerId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapAccount(rs)) : Optional.empty();
            }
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

    private static BankAccountRecord mapAccount(ResultSet rs) throws SQLException {
        Date accrualDate = rs.getDate("last_accrual_date");
        return new BankAccountRecord(
            UUID.fromString(rs.getString("player_id")),
            rs.getBigDecimal("balance"),
            rs.getBigDecimal("balance_cap"),
            rs.getInt("streak_days"),
            rs.getBigDecimal("rate_modifier"),
            Optional.ofNullable(accrualDate).map(Date::toLocalDate)
        );
    }

    private static PurchasedUpgradeRecord mapPurchasedUpgrade(ResultSet rs) throws SQLException {
        Timestamp purchasedAt = rs.getTimestamp("purchased_at");
        return new PurchasedUpgradeRecord(
            UUID.fromString(rs.getString("player_id")),
            rs.getString("upgrade_id"),
            purchasedAt.toInstant()
        );
    }

    @FunctionalInterface
    private interface TransactionWork {
        void execute(Connection connection) throws SQLException;
    }
}
