package dev.invisiblespiders.havenvault.plugin.persistence.serverbank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.invisiblespiders.havenvault.plugin.persistence.support.DriverManagerDataSource;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerBankRepositoryTest {
    private static final Path MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V5__server_bank_foundation.sql"
    );
    private static final Path REFUND_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V6__server_bank_refunds.sql"
    );
    private static final Path VOTING_MIGRATION = Path.of(
        "src/main/resources/db/havenvault/V7__server_bank_voting.sql"
    );

    @TempDir
    private Path tempDir;

    @Test
    void balanceDefaultsToZero() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("default.db"));

        ServerBankBalanceRecord balance = repo.balance();

        assertThat(balance.balance()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void balanceRecreatesMissingSingletonLedgerRow() throws Exception {
        DataSource ds = migratedDataSource("missing-ledger.db");
        try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate("DELETE FROM havenvault_server_bank_ledger WHERE ledger_id = 1");
        }
        ServerBankRepository repo = new ServerBankRepository(ds);

        ServerBankBalanceRecord balance = repo.balance();

        assertThat(balance.balance()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void donationIncreasesBalanceAndRecordsTransaction() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("donation.db"));
        UUID playerId = UUID.fromString("00000000-0000-0000-0000-000000000101");

        ServerBankBalanceRecord balance = repo.recordDonation(
            playerId,
            "SpiderFriend",
            new BigDecimal("125.50"),
            "serverbank-command"
        );

        assertThat(balance.balance()).isEqualByComparingTo(new BigDecimal("125.50"));
        List<ServerBankTransactionRecord> transactions = repo.recentTransactions(10);
        assertThat(transactions).hasSize(1);
        assertThat(transactions.getFirst().type()).isEqualTo(ServerBankTransactionType.PLAYER_DONATION);
        assertThat(transactions.getFirst().playerId()).contains(playerId);
        assertThat(transactions.getFirst().playerName()).contains("SpiderFriend");
        assertThat(transactions.getFirst().amount()).isEqualByComparingTo(new BigDecimal("125.50"));
        assertThat(transactions.getFirst().balanceAfter()).isEqualByComparingTo(new BigDecimal("125.50"));
        assertThat(transactions.getFirst().reason()).contains("serverbank-command");
    }

    @Test
    void adminAddAndRemoveAdjustBalanceAndRecordTransactions() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("admin.db"));

        repo.recordAdminAdjustment(
            new BigDecimal("500.00"),
            "Console",
            "seed balance"
        );
        ServerBankBalanceRecord balance = repo.recordAdminAdjustment(
            new BigDecimal("-125.00"),
            "Console",
            "event correction"
        );

        assertThat(balance.balance()).isEqualByComparingTo(new BigDecimal("375.00"));
        assertThat(repo.recentTransactions(10))
            .extracting(ServerBankTransactionRecord::type)
            .containsExactly(
                ServerBankTransactionType.ADMIN_ADJUSTMENT,
                ServerBankTransactionType.ADMIN_ADJUSTMENT
            );
    }

    @Test
    void removeCannotMakeBalanceNegative() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("negative.db"));
        repo.recordAdminAdjustment(new BigDecimal("5.00"), "Console", "seed balance");

        assertThatThrownBy(() -> repo.recordAdminAdjustment(
            new BigDecimal("-6.00"),
            "Console",
            "bad correction"
        )).isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("Insufficient server-bank balance");
        assertThat(repo.balance().balance()).isEqualByComparingTo(new BigDecimal("5.00"));
        assertThat(repo.recentTransactions(10)).hasSize(1);
    }

    @Test
    void recentTransactionsHonorsLimitAndNewestFirst() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("recent.db"));

        repo.recordAdminAdjustment(new BigDecimal("1.00"), "Console", "one");
        repo.recordAdminAdjustment(new BigDecimal("2.00"), "Console", "two");
        repo.recordAdminAdjustment(new BigDecimal("3.00"), "Console", "three");

        List<ServerBankTransactionRecord> transactions = repo.recentTransactions(2);

        assertThat(transactions).hasSize(2);
        assertThat(transactions.get(0).reason()).contains("three");
        assertThat(transactions.get(1).reason()).contains("two");
    }

    @Test
    void recentPlayerContributionsIncludesOnlyPlayerDonationSourcesNewestFirst() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("public-contributions.db"));
        UUID playerOne = UUID.fromString("00000000-0000-0000-0000-000000000111");
        UUID playerTwo = UUID.fromString("00000000-0000-0000-0000-000000000222");

        repo.recordDonation(playerOne, "WalletPlayer", new BigDecimal("10.00"), "donation");
        repo.recordAdminAdjustment(new BigDecimal("5.00"), "Console", "seed");
        repo.recordDonation(playerTwo, "BankPlayer", new BigDecimal("20.00"), "bank-transfer");
        repo.recordDonation(playerOne, "HiddenPlayer", new BigDecimal("30.00"), "internal-test");

        List<ServerBankTransactionRecord> contributions = repo.recentPlayerContributions(10);

        assertThat(contributions)
            .extracting(transaction -> transaction.playerName().orElseThrow())
            .containsExactly("BankPlayer", "WalletPlayer");
        assertThat(contributions)
            .extracting(transaction -> transaction.reason().orElseThrow())
            .containsExactly("bank-transfer", "donation");
    }

    @Test
    void findAllTransactionsReturnsEveryRowByIdAscending() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("all-transactions.db"));

        repo.recordAdminAdjustment(new BigDecimal("1.00"), "Console", "one");
        repo.recordAdminAdjustment(new BigDecimal("2.00"), "Console", "two");
        repo.recordAdminAdjustment(new BigDecimal("3.00"), "Console", "three");

        List<ServerBankTransactionRecord> transactions = repo.findAllTransactions();

        assertThat(transactions)
            .extracting(transaction -> transaction.reason().orElseThrow())
            .containsExactly("one", "two", "three");
        assertThat(transactions)
            .extracting(ServerBankTransactionRecord::id)
            .isSorted();
    }

    @Test
    void recordRefundCreatesNegativeTransactionAndRefundMetadata() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("refund.db"));
        UUID playerId = UUID.fromString("00000000-0000-0000-0000-000000000303");
        repo.recordDonation(playerId, "SpiderFriend", new BigDecimal("25.00"), "donation");
        ServerBankTransactionRecord original = repo.recentTransactions(1).getFirst();

        ServerBankRefundRecord refund = repo.recordRefund(original, "Admin", "mistake");

        assertThat(refund.originalTransactionId()).isEqualTo(original.id());
        assertThat(refund.refundTransactionId()).isPositive();
        assertThat(refund.actorName()).isEqualTo("Admin");
        assertThat(refund.reason()).isEqualTo("mistake");
        assertThat(repo.balance().balance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(repo.findRefundByOriginalTransactionId(original.id())).contains(refund);
        List<ServerBankTransactionRecord> transactions = repo.recentTransactions(2);
        assertThat(transactions.getFirst().type()).isEqualTo(ServerBankTransactionType.REFUND);
        assertThat(transactions.getFirst().amount()).isEqualByComparingTo(new BigDecimal("-25.00"));
        assertThat(transactions.getFirst().playerId()).contains(playerId);
    }

    @Test
    void recordRefundRejectsDuplicateOriginalTransaction() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("duplicate-refund.db"));
        UUID playerId = UUID.fromString("00000000-0000-0000-0000-000000000404");
        repo.recordDonation(playerId, "SpiderFriend", new BigDecimal("25.00"), "donation");
        ServerBankTransactionRecord original = repo.recentTransactions(1).getFirst();

        repo.recordRefund(original, "Admin", "first refund");

        assertThatThrownBy(() -> repo.recordRefund(original, "Admin", "second refund"))
            .isInstanceOf(Exception.class);
    }

    @Test
    void votePersistenceTracksActiveVoteBallotsResolutionRewardsExecutionsAndBoosts() throws Exception {
        ServerBankRepository repo = new ServerBankRepository(migratedDataSource("voting.db"));
        UUID playerId = UUID.fromString("00000000-0000-0000-0000-000000000505");
        Instant closesAt = Instant.parse("2026-06-13T01:15:00Z");
        Instant expiresAt = Instant.parse("2026-06-20T01:15:00Z");

        ServerBankVoteRecord vote = repo.createVote(
            "community-payout",
            "Community Payout",
            "Pays eligible players",
            new BigDecimal("10000.00"),
            Optional.of(new BigDecimal("5000.00")),
            true,
            closesAt,
            "{\"event\":\"community-payout\"}"
        );

        assertThat(repo.findActiveVote()).contains(vote);

        ServerBankBallotRecord ballot =
            repo.recordBallot(vote.id(), playerId, "SpiderFriend", "YES");
        assertThat(ballot.choice()).isEqualTo("YES");
        assertThatThrownBy(() -> repo.recordBallot(vote.id(), playerId, "SpiderFriend", "NO"))
            .isInstanceOf(Exception.class);

        ServerBankVoteResultRecord result =
            repo.resolveVote(vote.id(), "PASSED", 1, 0, 0, "threshold-met");
        assertThat(result.outcome()).isEqualTo("PASSED");
        assertThat(repo.findActiveVote()).isEmpty();

        ServerBankEventExecutionRecord execution =
            repo.recordEventExecution(vote.id(), "community-payout", "pay", "SUCCESS", "paid 1 player");
        assertThat(execution.actionType()).isEqualTo("pay");

        ServerBankQueuedRewardRecord reward = repo.queueReward(
            vote.id(),
            "community-payout",
            playerId,
            "SpiderFriend",
            "pay",
            "{\"amount\":\"250.00\"}",
            expiresAt
        );
        assertThat(repo.claimQueuedReward(reward.id(), Instant.parse("2026-06-14T01:15:00Z"))).isTrue();
        assertThat(repo.claimQueuedReward(reward.id(), Instant.parse("2026-06-14T01:16:00Z"))).isFalse();

        ServerBankQueuedRewardRecord expiringReward = repo.queueReward(
            vote.id(),
            "community-payout",
            UUID.fromString("00000000-0000-0000-0000-000000000606"),
            "OfflineFriend",
            "item",
            "{\"material\":\"DIAMOND\",\"amount\":3}",
            expiresAt
        );
        assertThat(repo.expireQueuedRewards(Instant.parse("2026-06-21T01:15:00Z"))).isEqualTo(1);
        assertThat(repo.claimQueuedReward(expiringReward.id(), Instant.parse("2026-06-21T01:16:00Z"))).isFalse();

        ServerBankInterestBoostRecord boost = repo.recordInterestBoost(
            vote.id(),
            "Interest Party",
            new BigDecimal("0.0025"),
            Instant.parse("2026-06-13T01:15:00Z"),
            Instant.parse("2026-06-13T02:15:00Z")
        );
        assertThat(repo.activeInterestBoosts(Instant.parse("2026-06-13T01:30:00Z"))).contains(boost);
        assertThat(repo.activeInterestBoosts(Instant.parse("2026-06-13T02:30:00Z"))).isEmpty();
    }

    private DataSource migratedDataSource(String fileName) throws Exception {
        DataSource ds = new DriverManagerDataSource("jdbc:sqlite:" + tempDir.resolve(fileName));
        try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(Files.readString(MIGRATION));
            if (Files.exists(REFUND_MIGRATION)) {
                s.executeUpdate(Files.readString(REFUND_MIGRATION));
            }
            if (Files.exists(VOTING_MIGRATION)) {
                s.executeUpdate(Files.readString(VOTING_MIGRATION));
            }
        }
        return ds;
    }
}
