package pl.sylwestergladki.split_payment_api.expenses.domain.repository;

import pl.sylwestergladki.split_payment_api.expenses.domain.model.Expense;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.ExpenseId;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;

import java.util.List;
import java.util.Optional;

public interface ExpenseRepository {

    Expense save(Expense expense);

    List<Expense> findAllByGroupId(GroupId groupId);

    Optional<Expense> findById(ExpenseId expenseId);

    void deleteById(ExpenseId expenseId);
}
