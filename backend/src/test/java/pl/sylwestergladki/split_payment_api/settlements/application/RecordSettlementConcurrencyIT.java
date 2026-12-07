package pl.sylwestergladki.split_payment_api.settlements.application;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import pl.sylwestergladki.split_payment_api.expenses.application.CreateExpenseUseCase;
import pl.sylwestergladki.split_payment_api.expenses.application.UpdateExpenseUseCase;
import pl.sylwestergladki.split_payment_api.expenses.domain.exception.ExpenseVersionConflictException;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.Expense;
import pl.sylwestergladki.split_payment_api.expenses.domain.repository.ExpenseRepository;
import pl.sylwestergladki.split_payment_api.groups.domain.Group;
import pl.sylwestergladki.split_payment_api.groups.domain.repository.GroupRepository;
import pl.sylwestergladki.split_payment_api.identity.domain.AppUser;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;
import pl.sylwestergladki.split_payment_api.identity.infrastructure.persistence.AppUserPersistenceAdapter;
import pl.sylwestergladki.split_payment_api.settlements.domain.exception.SettlementNotAllowedException;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.IdempotencyKey;
import pl.sylwestergladki.split_payment_api.settlements.domain.repository.SettlementRepository;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RecordSettlementConcurrencyIT {

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17")
            .withDatabaseName("splitpayment")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> 5);
        registry.add("spring.datasource.hikari.connection-init-sql", () ->
                "SET lock_timeout = '15s'; SET statement_timeout = '20s'");
    }

    @Autowired private RecordSettlementUseCase recordSettlement;
    @Autowired private CreateExpenseUseCase createExpense;
    @Autowired private UpdateExpenseUseCase updateExpense;
    @Autowired private CalculateGroupBalancesUseCase calculateBalances;
    @Autowired private GroupRepository groups;
    @Autowired private ExpenseRepository expenses;
    @Autowired private SettlementRepository settlements;
    @Autowired private AppUserPersistenceAdapter users;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void shouldRejectSecondFullSettlement() throws Exception {
        Scenario s = scenario();
        assertThat(concurrent(() -> settle(s, "100.00"), () -> settle(s, "100.00"), false))
                .isEqualTo(Outcome.SETTLEMENT_REJECTED);
        assertState(s, 1, "0.00");
    }

    @Test
    void shouldAcceptTwoHalfSettlements() throws Exception {
        Scenario s = scenario();
        assertThat(concurrent(() -> settle(s, "50.00"), () -> settle(s, "50.00"), false))
                .isEqualTo(Outcome.ACCEPTED);
        assertState(s, 2, "0.00");
    }

    @Test
    void shouldRejectConcurrentOverpayment() throws Exception {
        Scenario s = scenario();
        assertThat(concurrent(() -> settle(s, "60.00"), () -> settle(s, "60.00"), false))
                .isEqualTo(Outcome.SETTLEMENT_REJECTED);
        assertState(s, 1, "-40.00");
    }

    @Test
    void shouldAcceptTwoPartialSettlements() throws Exception {
        Scenario s = scenario();
        assertThat(concurrent(() -> settle(s, "30.00"), () -> settle(s, "40.00"), false))
                .isEqualTo(Outcome.ACCEPTED);
        assertState(s, 2, "-30.00");
    }

    @Test
    void shouldAcceptSettlementAfterFirstTransactionRollsBack() throws Exception {
        Scenario s = scenario();
        assertThat(concurrent(() -> settle(s, "100.00"), () -> settle(s, "100.00"), true))
                .isEqualTo(Outcome.ACCEPTED);
        assertState(s, 1, "0.00");
    }

    @Test
    void shouldValidateSettlementAgainstUpdatedExpense() throws Exception {
        Scenario s = scenario();
        assertThat(concurrent(() -> update(s, "100.00"), () -> settle(s, "100.00"), false))
                .isEqualTo(Outcome.SETTLEMENT_REJECTED);
        assertState(s, 0, "-50.00");
    }

    @Test
    void shouldRejectSecondExpenseUpdateWithSameVersion() throws Exception {
        Scenario s = scenario();
        assertThat(concurrent(() -> update(s, "300.00"), () -> update(s, "400.00"), false))
                .isEqualTo(Outcome.VERSION_CONFLICT);
        Expense saved = expenses.findById(s.expense().id()).orElseThrow();
        assertThat(saved.amount()).isEqualTo(Money.of("300.00"));
        assertThat(saved.version()).isEqualTo(s.expense().version() + 1);
        assertState(s, 0, "-150.00");
    }

    @Test
    void shouldAllowOperationsInDifferentGroups() throws Exception {
        Scenario first = scenario();
        Scenario second = scenario();
        CountDownLatch ready = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> a = executor.submit(() -> transaction().executeWithoutResult(status -> {
                settle(first, "100.00");
                ready.countDown();
                await(release);
            }));
            await(ready);
            Future<?> b = executor.submit(() -> settle(second, "100.00"));
            b.get(5, TimeUnit.SECONDS);
            assertThat(a.isDone()).isFalse();
            release.countDown();
            a.get(10, TimeUnit.SECONDS);
            assertState(first, 1, "0.00");
            assertState(second, 1, "0.00");
        } finally {
            release.countDown();
            executor.shutdownNow();
            executor.awaitTermination(25, TimeUnit.SECONDS);
        }
    }

    private Outcome concurrent(Runnable first, Runnable second, boolean rollback) throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<Integer> firstPid = new CompletableFuture<>();
        CompletableFuture<Integer> secondPid = new CompletableFuture<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> a = executor.submit(() -> transaction().executeWithoutResult(status -> {
                first.run();
                firstPid.complete(pid());
                await(release);
                if (rollback) {
                    status.setRollbackOnly();
                }
            }));
            int blocker = firstPid.get(10, TimeUnit.SECONDS);
            Future<Outcome> b = executor.submit(() -> outcome(() -> transaction().executeWithoutResult(status -> {
                secondPid.complete(pid());
                second.run();
            })));
            int blocked = secondPid.get(10, TimeUnit.SECONDS);
            awaitBlocked(blocked, blocker);
            assertThat(b.isDone()).isFalse();
            release.countDown();
            a.get(10, TimeUnit.SECONDS);
            return b.get(10, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            executor.shutdownNow();
            executor.awaitTermination(25, TimeUnit.SECONDS);
        }
    }

    private Outcome outcome(Runnable operation) {
        try {
            operation.run();
            return Outcome.ACCEPTED;
        } catch (SettlementNotAllowedException e) {
            return Outcome.SETTLEMENT_REJECTED;
        } catch (ExpenseVersionConflictException e) {
            return Outcome.VERSION_CONFLICT;
        }
    }

    private void awaitBlocked(int blocked, int blocker) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Boolean waiting = jdbc.queryForObject(
                    "SELECT CAST(? AS integer) = ANY(pg_blocking_pids(CAST(? AS integer)))",
                    Boolean.class, blocker, blocked);
            if (Boolean.TRUE.equals(waiting)) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Second transaction did not wait for the first transaction");
    }

    private int pid() {
        return jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
    }

    private TransactionTemplate transaction() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setTimeout(30);
        return template;
    }

    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(20, TimeUnit.SECONDS)) {
                throw new AssertionError("Latch timeout");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private Scenario scenario() {
        UserId creditor = user();
        UserId debtor = user();
        Group group = Group.create("Concurrency test", creditor);
        group.addMember(debtor);
        group = groups.save(group);
        Expense expense = createExpense.execute(group.id(), "Dinner", Money.of("200.00"),
                creditor, List.of(creditor, debtor), creditor);
        return new Scenario(group, creditor, debtor, expense);
    }

    private UserId user() {
        String id = UUID.randomUUID().toString();
        return users.save(AppUser.register(id, id + "@example.com", "Test user")).id();
    }

    private void settle(Scenario s, String amount) {
        recordSettlement.execute(s.group().id(), s.debtor(), s.creditor(), Money.of(amount),
                new IdempotencyKey(UUID.randomUUID()),s.debtor());
    }

    private void update(Scenario s, String amount) {
        updateExpense.execute(s.group().id(), s.expense().id(), "Updated dinner", Money.of(amount),
                s.creditor(), List.of(s.creditor(), s.debtor()), s.expense().version(), s.creditor());
    }

    private void assertState(Scenario s, int count, String debtorBalance) {
        assertThat(settlements.findAllByGroupId(s.group().id())).hasSize(count);
        var balances = calculateBalances.execute(s.group().id(), s.creditor());
        assertThat(balances).hasSize(2);
        assertThat(balances.stream().filter(b -> b.userId().equals(s.debtor())).findFirst().orElseThrow()
                .balance().amount()).isEqualByComparingTo(debtorBalance);
        assertThat(balances.stream().filter(b -> b.userId().equals(s.creditor())).findFirst().orElseThrow()
                .balance().amount()).isEqualByComparingTo(new java.math.BigDecimal(debtorBalance).negate());
    }

    private record Scenario(Group group, UserId creditor, UserId debtor, Expense expense) {}

    private enum Outcome { ACCEPTED, SETTLEMENT_REJECTED, VERSION_CONFLICT }
}