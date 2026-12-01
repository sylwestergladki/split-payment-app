package pl.sylwestergladki.split_payment_api.expenses.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.Expense;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.ExpenseId;
import pl.sylwestergladki.split_payment_api.expenses.domain.repository.ExpenseRepository;
import pl.sylwestergladki.split_payment_api.groups.domain.Group;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.groups.domain.exception.GroupNotFoundException;
import pl.sylwestergladki.split_payment_api.groups.domain.repository.GroupRepository;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;

import java.util.NoSuchElementException;

@Service
public class DeleteExpenseUseCase {

    private final ExpenseRepository expenseRepository;
    private final GroupRepository groupRepository;

    public DeleteExpenseUseCase(
            ExpenseRepository expenseRepository,
            GroupRepository groupRepository
    ) {
        this.expenseRepository = expenseRepository;
        this.groupRepository = groupRepository;
    }

    @Transactional
    public void execute(
            GroupId groupId,
            ExpenseId expenseId,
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

        expenseRepository.deleteById(expense.id());
    }
}
