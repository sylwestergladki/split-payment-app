package pl.sylwestergladki.split_payment_api.expenses.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.Expense;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.ExpenseId;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ExpensePersistenceAdapterIT {

    @Container
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17")
                    .withDatabaseName("splitpayment")
                    .withUsername("test")
                    .withPassword("test");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private ExpensePersistenceAdapter adapter;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldSaveExpenseAndAllSplits() {
        UserId user1 = new UserId(UUID.randomUUID());
        UserId user2 = new UserId(UUID.randomUUID());
        UserId user3 = new UserId(UUID.randomUUID());

        GroupId groupId = new GroupId(UUID.randomUUID());

        insertUser(user1);
        insertUser(user2);
        insertUser(user3);
        insertGroup(groupId, user1);

        Expense expense = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                user1,
                List.of(user1, user2, user3)
        );

        Expense savedExpense = adapter.save(expense);

        assertThat(savedExpense.id()).isEqualTo(expense.id());
        assertThat(savedExpense.groupId()).isEqualTo(groupId);
        assertThat(savedExpense.amount()).isEqualTo(Money.of("100.00"));
        assertThat(savedExpense.splits()).hasSize(3);

        assertThat(countExpenses(expense.id())).isEqualTo(1);
        assertThat(countSplits(expense.id())).isEqualTo(3);

        assertThat(sumSplits(expense.id()))
                .isEqualByComparingTo("100.00");
    }

    @Test
    void shouldFindExpenseById() {
        UserId user1 = new UserId(UUID.randomUUID());
        UserId user2 = new UserId(UUID.randomUUID());

        GroupId groupId = new GroupId(UUID.randomUUID());

        insertUser(user1);
        insertUser(user2);
        insertGroup(groupId, user1);

        Expense expense = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                user1,
                List.of(user1, user2)
        );

        adapter.save(expense);

        Expense foundExpense = adapter.findById(expense.id())
                .orElseThrow();

        assertThat(foundExpense.id()).isEqualTo(expense.id());
        assertThat(foundExpense.groupId()).isEqualTo(groupId);
        assertThat(foundExpense.amount()).isEqualTo(Money.of("100.00"));
        assertThat(foundExpense.splits()).hasSize(2);
    }

    @Test
    void shouldReturnEmptyOptionalWhenExpenseDoesNotExist() {
        ExpenseId expenseId = new ExpenseId(UUID.randomUUID());

        assertThat(adapter.findById(expenseId)).isEmpty();
    }

    @Test
    void shouldFindAllExpensesByGroupId() {
        UserId user1 = new UserId(UUID.randomUUID());
        UserId user2 = new UserId(UUID.randomUUID());

        GroupId groupId = new GroupId(UUID.randomUUID());
        GroupId otherGroupId = new GroupId(UUID.randomUUID());

        insertUser(user1);
        insertUser(user2);

        insertGroup(groupId, user1);
        insertGroup(otherGroupId, user1);

        Expense dinner = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                user1,
                List.of(user1, user2)
        );

        Expense taxi = Expense.create(
                groupId,
                "Taxi",
                Money.of("30.00"),
                user2,
                List.of(user1, user2)
        );

        Expense otherExpense = Expense.create(
                otherGroupId,
                "Hotel",
                Money.of("200.00"),
                user1,
                List.of(user1)
        );

        adapter.save(dinner);
        adapter.save(taxi);
        adapter.save(otherExpense);

        List<Expense> expenses = adapter.findAllByGroupId(groupId);

        assertThat(expenses).hasSize(2);

        assertThat(expenses)
                .extracting(Expense::id)
                .containsExactlyInAnyOrder(
                        dinner.id(),
                        taxi.id()
                );

        assertThat(expenses)
                .flatExtracting(Expense::splits)
                .hasSize(4);

        assertThat(expenses)
                .extracting(Expense::groupId)
                .containsOnly(groupId);
    }

    @Test
    void shouldReturnEmptyListWhenGroupHasNoExpenses() {
        UserId user = new UserId(UUID.randomUUID());
        GroupId groupId = new GroupId(UUID.randomUUID());

        insertUser(user);
        insertGroup(groupId, user);

        List<Expense> expenses = adapter.findAllByGroupId(groupId);

        assertThat(expenses).isEmpty();
    }

    @Test
    void shouldUpdateExpenseAndReplaceSplits() {
        UserId user1 = new UserId(UUID.randomUUID());
        UserId user2 = new UserId(UUID.randomUUID());
        UserId user3 = new UserId(UUID.randomUUID());

        GroupId groupId = new GroupId(UUID.randomUUID());

        insertUser(user1);
        insertUser(user2);
        insertUser(user3);
        insertGroup(groupId, user1);

        Expense expense = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                user1,
                List.of(user1, user2, user3)
        );

        adapter.save(expense);

        Expense updatedExpense = expense.update(
                "Updated dinner",
                Money.of("150.00"),
                user2,
                List.of(user1, user2)
        );

        adapter.save(updatedExpense);

        Expense foundExpense = adapter.findById(expense.id())
                .orElseThrow();

        assertThat(foundExpense.id()).isEqualTo(expense.id());
        assertThat(foundExpense.groupId()).isEqualTo(groupId);
        assertThat(foundExpense.description()).isEqualTo("Updated dinner");
        assertThat(foundExpense.amount()).isEqualTo(Money.of("150.00"));
        assertThat(foundExpense.paidBy()).isEqualTo(user2);
        assertThat(foundExpense.splits()).hasSize(2);

        assertThat(countExpenses(expense.id())).isEqualTo(1);
        assertThat(countSplits(expense.id())).isEqualTo(2);

        assertThat(sumSplits(expense.id()))
                .isEqualByComparingTo("150.00");
    }

    @Test
    void shouldDeleteExpenseAndAllSplits() {
        UserId user1 = new UserId(UUID.randomUUID());
        UserId user2 = new UserId(UUID.randomUUID());

        GroupId groupId = new GroupId(UUID.randomUUID());

        insertUser(user1);
        insertUser(user2);
        insertGroup(groupId, user1);

        Expense expense = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                user1,
                List.of(user1, user2)
        );

        adapter.save(expense);

        assertThat(countExpenses(expense.id())).isEqualTo(1);
        assertThat(countSplits(expense.id())).isEqualTo(2);

        adapter.deleteById(expense.id());

        assertThat(adapter.findById(expense.id())).isEmpty();
        assertThat(countExpenses(expense.id())).isZero();
        assertThat(countSplits(expense.id())).isZero();
    }

    private Integer countExpenses(ExpenseId expenseId) {
        return jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM expenses
                WHERE id = ?
                """,
                Integer.class,
                expenseId.value()
        );
    }

    private Integer countSplits(ExpenseId expenseId) {
        return jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM expense_splits
                WHERE expense_id = ?
                """,
                Integer.class,
                expenseId.value()
        );
    }

    private BigDecimal sumSplits(ExpenseId expenseId) {
        return jdbcTemplate.queryForObject(
                """
                SELECT SUM(amount)
                FROM expense_splits
                WHERE expense_id = ?
                """,
                BigDecimal.class,
                expenseId.value()
        );
    }

    private void insertUser(UserId userId) {
        jdbcTemplate.update(
                """
                INSERT INTO app_users (
                    id,
                    keycloak_subject,
                    email,
                    display_name,
                    created_at,
                    updated_at
                )
                VALUES (?, ?, ?, ?, NOW(), NOW())
                """,
                userId.value(),
                UUID.randomUUID().toString(),
                "test-" + userId.value() + "@example.com",
                "Test User"
        );
    }

    private void insertGroup(GroupId groupId, UserId creatorId) {
        jdbcTemplate.update(
                """
                INSERT INTO groups (
                    id,
                    name,
                    created_by,
                    created_at
                )
                VALUES (?, ?, ?, NOW())
                """,
                groupId.value(),
                "Test group",
                creatorId.value()
        );
    }
}