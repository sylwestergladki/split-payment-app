package pl.sylwestergladki.split_payment_api.expenses.domain.model;

import org.junit.jupiter.api.Test;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ExpenseTest {

    private final GroupId groupId = GroupId.generate();

    private UserId user() {
        return new UserId(UUID.randomUUID());
    }

    @Test
    void shouldCreateExpenseWithEqualSplits() {
        UserId first = user();
        UserId second = user();
        UserId third = user();

        Expense expense = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                first,
                List.of(first, second, third)
        );

        assertNotNull(expense.id());
        assertEquals("Dinner", expense.description());
        assertEquals(first, expense.paidBy());
        assertEquals(3, expense.splits().size());

        BigDecimal total = expense.splits().stream()
                .map(split -> split.amount().amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(0, new BigDecimal("100.00").compareTo(total));

        long sharesOf3334 = expense.splits().stream()
                .filter(split -> split.amount().equals(Money.of("33.34")))
                .count();

        assertEquals(1, sharesOf3334);
    }

    @Test
    void shouldRejectPayerWhoIsNotParticipant() {
        UserId payer = user();
        UserId participant = user();

        assertThrows(
                IllegalArgumentException.class,
                () -> Expense.create(
                        groupId,
                        "Dinner",
                        Money.of("100.00"),
                        payer,
                        List.of(participant)
                )
        );
    }

    @Test
    void shouldRejectDuplicateParticipants() {
        UserId participant = user();

        assertThrows(
                IllegalArgumentException.class,
                () -> Expense.create(
                        groupId,
                        "Dinner",
                        Money.of("100.00"),
                        participant,
                        List.of(participant, participant)
                )
        );
    }

    @Test
    void shouldRejectZeroAmount() {
        UserId participant = user();

        assertThrows(
                IllegalArgumentException.class,
                () -> Expense.create(
                        groupId,
                        "Dinner",
                        Money.of("0.00"),
                        participant,
                        List.of(participant)
                )
        );
    }

    @Test
    void shouldRejectEmptyParticipants() {
        UserId payer = user();

        assertThrows(
                IllegalArgumentException.class,
                () -> Expense.create(
                        groupId,
                        "Dinner",
                        Money.of("10.00"),
                        payer,
                        List.of()
                )
        );
    }

    @Test
    void shouldSplitOneCentBetweenThreeParticipants() {
        UserId first = user();
        UserId second = user();
        UserId third = user();

        Expense expense = Expense.create(
                groupId,
                "Tiny expense",
                Money.of("0.01"),
                first,
                List.of(first, second, third)
        );

        long positiveShares = expense.splits().stream()
                .filter(split -> split.amount().amount().signum() > 0)
                .count();

        assertEquals(1, positiveShares);
    }

    @Test
    void shouldProduceSameSplitsRegardlessOfParticipantOrder() {
        UserId first = user();
        UserId second = user();
        UserId third = user();

        Expense firstExpense = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                first,
                List.of(first, second, third)
        );

        Expense secondExpense = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                first,
                List.of(third, first, second)
        );

        assertEquals(firstExpense.splits(), secondExpense.splits());
    }

    @Test
    void shouldCreateExpenseWithInitialVersion() {
        UserId payer = user();

        Expense expense = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                payer,
                List.of(payer)
        );

        assertEquals(0L, expense.version());
    }

    @Test
    void shouldReconstituteExpenseWithExistingVersion() {
        UserId payer = user();
        ExpenseId expenseId = ExpenseId.generate();
        Instant createdAt = Instant.now();

        Expense expense = Expense.reconstitute(
                expenseId,
                groupId,
                "Dinner",
                Money.of("100.00"),
                payer,
                List.of(
                        new ExpenseSplit(
                                payer,
                                Money.of("100.00")
                        )
                ),
                createdAt,
                5L
        );

        assertAll(
                () -> assertEquals(expenseId, expense.id()),
                () -> assertEquals(groupId, expense.groupId()),
                () -> assertEquals("Dinner", expense.description()),
                () -> assertEquals(Money.of("100.00"), expense.amount()),
                () -> assertEquals(payer, expense.paidBy()),
                () -> assertEquals(createdAt, expense.createdAt()),
                () -> assertEquals(5L, expense.version())
        );
    }

    @Test
    void shouldPreserveVersionWhenUpdatingExpense() {
        UserId first = user();
        UserId second = user();
        ExpenseId expenseId = ExpenseId.generate();
        Instant createdAt = Instant.now();

        Expense expense = Expense.reconstitute(
                expenseId,
                groupId,
                "Dinner",
                Money.of("100.00"),
                first,
                List.of(
                        new ExpenseSplit(first, Money.of("50.00")),
                        new ExpenseSplit(second, Money.of("50.00"))
                ),
                createdAt,
                3L
        );

        Expense updated = expense.update(
                "Updated dinner",
                Money.of("150.00"),
                second,
                List.of(first, second)
        );

        assertAll(
                () -> assertNotSame(expense, updated),
                () -> assertEquals(expense.id(), updated.id()),
                () -> assertEquals(expense.groupId(), updated.groupId()),
                () -> assertEquals(expense.createdAt(), updated.createdAt()),
                () -> assertEquals(3L, updated.version()),
                () -> assertEquals("Updated dinner", updated.description()),
                () -> assertEquals(Money.of("150.00"), updated.amount()),
                () -> assertEquals(second, updated.paidBy()),
                () -> assertEquals(2, updated.splits().size()),
                () -> assertTrue(updated.splits().stream()
                        .allMatch(split ->
                                split.amount().equals(Money.of("75.00"))
                        )),
                () -> assertEquals("Dinner", expense.description()),
                () -> assertEquals(Money.of("100.00"), expense.amount()),
                () -> assertEquals(first, expense.paidBy()),
                () -> assertEquals(3L, expense.version()),
                () -> assertTrue(expense.splits().stream()
                        .allMatch(split ->
                                split.amount().equals(Money.of("50.00"))
                        ))
        );
    }

    @Test
    void shouldRejectNegativeVersion() {
        UserId payer = user();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> Expense.reconstitute(
                        ExpenseId.generate(),
                        groupId,
                        "Dinner",
                        Money.of("100.00"),
                        payer,
                        List.of(
                                new ExpenseSplit(
                                        payer,
                                        Money.of("100.00")
                                )
                        ),
                        Instant.now(),
                        -1L
                )
        );

        assertEquals(
                "Expense version cannot be negative",
                exception.getMessage()
        );
    }
}