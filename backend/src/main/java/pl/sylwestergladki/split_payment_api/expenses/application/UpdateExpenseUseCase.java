package pl.sylwestergladki.split_payment_api.expenses.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

@Service
public class UpdateExpenseUseCase {

    private final ExpenseRepository expenseRepository;
    private final GroupRepository groupRepository;

    public UpdateExpenseUseCase(
            ExpenseRepository expenseRepository,
            GroupRepository groupRepository
    ) {
        this.expenseRepository = expenseRepository;
        this.groupRepository = groupRepository;
    }

    @Transactional
    public Expense execute(
            GroupId groupId,
            ExpenseId expenseId,
            String description,
            Money amount,
            UserId paidBy,
            List<UserId> participants,
            long expectedVersion,
            UserId requestedBy
    ) {
        Group group = groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(GroupNotFoundException::new);

        if (!group.hasMember(requestedBy)) {
            throw new GroupNotFoundException();
        }

        Expense expense = expenseRepository.findById(expenseId)
                .filter(existing -> existing.groupId().equals(groupId))
                .orElseThrow(() ->
                        new NoSuchElementException("Expense not found")
                );

        if (expense.version() != expectedVersion) {
            throw new ExpenseVersionConflictException();
        }

        if (!group.hasMember(paidBy)) {
            throw new IllegalArgumentException(
                    "Payer must be a group member"
            );
        }

        if (participants == null || participants.stream()
                .anyMatch(userId ->
                        userId == null || !group.hasMember(userId)
                )) {
            throw new IllegalArgumentException(
                    "All participants must be group members"
            );
        }

        Expense updated = expense.update(
                description,
                amount,
                paidBy,
                participants
        );

        return expenseRepository.save(updated);
    }
}