package pl.sylwestergladki.split_payment_api.expenses.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pl.sylwestergladki.split_payment_api.expenses.domain.exception.ExpenseVersionConflictException;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.Expense;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.ExpenseId;
import pl.sylwestergladki.split_payment_api.expenses.domain.repository.ExpenseRepository;
import pl.sylwestergladki.split_payment_api.groups.domain.Group;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.groups.domain.exception.GroupNotFoundException;
import pl.sylwestergladki.split_payment_api.groups.domain.repository.GroupRepository;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UpdateExpenseUseCaseTest {

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private GroupRepository groupRepository;

    @InjectMocks
    private UpdateExpenseUseCase useCase;

    private Group group;
    private GroupId groupId;
    private UserId payer;
    private UserId participant;
    private UserId outsider;
    private Expense expense;
    private ExpenseId expenseId;

    @BeforeEach
    void setUp() {
        payer = new UserId(UUID.randomUUID());
        participant = new UserId(UUID.randomUUID());
        outsider = new UserId(UUID.randomUUID());

        group = Group.create("Mountain trip", payer);
        group.addMember(participant);

        groupId = group.id();

        Expense created = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                payer,
                List.of(payer, participant)
        );

        expense = Expense.reconstitute(
                created.id(),
                created.groupId(),
                created.description(),
                created.amount(),
                created.paidBy(),
                created.splits(),
                created.createdAt(),
                3L
        );

        expenseId = expense.id();
    }

    @Test
    void shouldUpdateExpenseWhenVersionMatches() {
        mockExistingExpense();

        when(expenseRepository.save(any(Expense.class)))
                .thenAnswer(invocation -> {
                    Expense updated = invocation.getArgument(0);

                    return Expense.reconstitute(
                            updated.id(),
                            updated.groupId(),
                            updated.description(),
                            updated.amount(),
                            updated.paidBy(),
                            updated.splits(),
                            updated.createdAt(),
                            updated.version() + 1
                    );
                });

        Expense result = executeUpdate(3L);

        assertAll(
                () -> assertEquals(expenseId, result.id()),
                () -> assertEquals(groupId, result.groupId()),
                () -> assertEquals("Updated dinner", result.description()),
                () -> assertEquals(Money.of("150.00"), result.amount()),
                () -> assertEquals(payer, result.paidBy()),
                () -> assertEquals(expense.createdAt(), result.createdAt()),
                () -> assertEquals(4L, result.version()),
                () -> assertEquals(2, result.splits().size()),
                () -> assertTrue(result.splits().stream()
                        .allMatch(split ->
                                split.amount().equals(Money.of("75.00"))
                        ))
        );

        ArgumentCaptor<Expense> captor =
                ArgumentCaptor.forClass(Expense.class);

        InOrder inOrder = inOrder(
                groupRepository,
                expenseRepository
        );

        inOrder.verify(groupRepository)
                .findByIdForUpdate(groupId);

        inOrder.verify(expenseRepository)
                .findById(expenseId);

        inOrder.verify(expenseRepository)
                .save(captor.capture());

        Expense submitted = captor.getValue();

        assertEquals(3L, submitted.version());
        assertEquals("Updated dinner", submitted.description());
        assertEquals(Money.of("150.00"), submitted.amount());
    }

    @Test
    void shouldRejectStaleExpenseVersion() {
        mockExistingExpense();

        ExpenseVersionConflictException exception = assertThrows(
                ExpenseVersionConflictException.class,
                () -> executeUpdate(2L)
        );

        assertEquals(
                "The expense has been modified. Refresh the expense and try again.",
                exception.getMessage()
        );

        verify(expenseRepository, never())
                .save(any(Expense.class));

        assertEquals(3L, expense.version());
        assertEquals("Dinner", expense.description());
        assertEquals(Money.of("100.00"), expense.amount());
    }

    @Test
    void shouldRejectVersionHigherThanCurrentVersion() {
        mockExistingExpense();

        assertThrows(
                ExpenseVersionConflictException.class,
                () -> executeUpdate(4L)
        );

        verify(expenseRepository, never())
                .save(any(Expense.class));
    }

    @Test
    void shouldRejectNegativeVersion() {
        mockExistingExpense();

        assertThrows(
                ExpenseVersionConflictException.class,
                () -> executeUpdate(-1L)
        );

        verify(expenseRepository, never())
                .save(any(Expense.class));
    }

    @Test
    void shouldRejectUpdateWhenGroupDoesNotExist() {
        when(groupRepository.findByIdForUpdate(groupId))
                .thenReturn(Optional.empty());

        assertThrows(
                GroupNotFoundException.class,
                () -> executeUpdate(3L)
        );

        verifyNoInteractions(expenseRepository);
    }

    @Test
    void shouldRejectUpdateWhenRequesterIsNotGroupMember() {
        when(groupRepository.findByIdForUpdate(groupId))
                .thenReturn(Optional.of(group));

        assertThrows(
                GroupNotFoundException.class,
                () -> useCase.execute(
                        groupId,
                        expenseId,
                        "Updated dinner",
                        Money.of("150.00"),
                        payer,
                        List.of(payer, participant),
                        3L,
                        outsider
                )
        );

        verifyNoInteractions(expenseRepository);
    }

    @Test
    void shouldRejectUpdateWhenExpenseDoesNotExist() {
        when(groupRepository.findByIdForUpdate(groupId))
                .thenReturn(Optional.of(group));

        when(expenseRepository.findById(expenseId))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> executeUpdate(3L)
        );

        verify(expenseRepository, never())
                .save(any(Expense.class));
    }

    @Test
    void shouldRejectExpenseBelongingToDifferentGroup() {
        Group anotherGroup = Group.create(
                "Another trip",
                payer
        );

        Expense anotherExpense = Expense.create(
                anotherGroup.id(),
                "Another dinner",
                Money.of("100.00"),
                payer,
                List.of(payer)
        );

        when(groupRepository.findByIdForUpdate(groupId))
                .thenReturn(Optional.of(group));

        when(expenseRepository.findById(anotherExpense.id()))
                .thenReturn(Optional.of(anotherExpense));

        assertThrows(
                NoSuchElementException.class,
                () -> useCase.execute(
                        groupId,
                        anotherExpense.id(),
                        "Updated dinner",
                        Money.of("150.00"),
                        payer,
                        List.of(payer, participant),
                        0L,
                        payer
                )
        );

        verify(expenseRepository, never())
                .save(any(Expense.class));
    }

    @Test
    void shouldRejectPayerWhoIsNotGroupMember() {
        mockExistingExpense();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> useCase.execute(
                        groupId,
                        expenseId,
                        "Updated dinner",
                        Money.of("150.00"),
                        outsider,
                        List.of(payer, outsider),
                        3L,
                        payer
                )
        );

        assertEquals(
                "Payer must be a group member",
                exception.getMessage()
        );

        verify(expenseRepository, never())
                .save(any(Expense.class));
    }

    @Test
    void shouldRejectParticipantWhoIsNotGroupMember() {
        mockExistingExpense();

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> useCase.execute(
                        groupId,
                        expenseId,
                        "Updated dinner",
                        Money.of("150.00"),
                        payer,
                        List.of(payer, outsider),
                        3L,
                        payer
                )
        );

        assertEquals(
                "All participants must be group members",
                exception.getMessage()
        );

        verify(expenseRepository, never())
                .save(any(Expense.class));
    }

    @Test
    void shouldRejectNullParticipants() {
        mockExistingExpense();

        assertThrows(
                IllegalArgumentException.class,
                () -> useCase.execute(
                        groupId,
                        expenseId,
                        "Updated dinner",
                        Money.of("150.00"),
                        payer,
                        null,
                        3L,
                        payer
                )
        );

        verify(expenseRepository, never())
                .save(any(Expense.class));
    }

    @Test
    void shouldRejectDuplicateParticipants() {
        mockExistingExpense();

        assertThrows(
                IllegalArgumentException.class,
                () -> useCase.execute(
                        groupId,
                        expenseId,
                        "Updated dinner",
                        Money.of("150.00"),
                        payer,
                        List.of(payer, participant, participant),
                        3L,
                        payer
                )
        );

        verify(expenseRepository, never())
                .save(any(Expense.class));
    }

    private void mockExistingExpense() {
        when(groupRepository.findByIdForUpdate(groupId))
                .thenReturn(Optional.of(group));

        when(expenseRepository.findById(expenseId))
                .thenReturn(Optional.of(expense));
    }

    private Expense executeUpdate(long expectedVersion) {
        return useCase.execute(
                groupId,
                expenseId,
                "Updated dinner",
                Money.of("150.00"),
                payer,
                List.of(payer, participant),
                expectedVersion,
                payer
        );
    }
}