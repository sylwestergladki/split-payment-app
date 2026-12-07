package pl.sylwestergladki.split_payment_api.expenses.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import pl.sylwestergladki.split_payment_api.expenses.domain.exception.ExpenseVersionConflictException;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.Expense;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.ExpenseId;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.ExpenseSplit;
import pl.sylwestergladki.split_payment_api.expenses.domain.repository.ExpenseRepository;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;

import java.util.List;
import java.util.Optional;

@Repository
@Transactional
public class ExpensePersistenceAdapter implements ExpenseRepository {

    private final SpringDataExpenseRepository repository;
    private final EntityManager entityManager;

    public ExpensePersistenceAdapter(
            SpringDataExpenseRepository repository,
            EntityManager entityManager
    ) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    @Override
    public Expense save(Expense expense) {
        return repository.findById(expense.id().value())
                .map(existing -> update(existing, expense))
                .orElseGet(() -> create(expense));
    }

    private Expense create(Expense expense) {
        if (expense.version() != 0L) {
            throw new ExpenseVersionConflictException();
        }

        ExpenseEntity entity = toEntity(expense);

        ExpenseEntity savedEntity = repository.saveAndFlush(entity);

        return toDomain(savedEntity);
    }

    private Expense update(
            ExpenseEntity existing,
            Expense expense
    ) {
        long currentVersion = existing.getVersion();

        if (currentVersion != expense.version()) {
            throw new ExpenseVersionConflictException();
        }

        existing.update(
                expense.description(),
                expense.amount().amount(),
                expense.paidBy().value()
        );

        List<ExpenseSplitEntity> newSplits =
                expense.splits().stream()
                        .map(split -> new ExpenseSplitEntity(
                                split.userId().value(),
                                split.amount().amount()
                        ))
                        .toList();

        existing.replaceSplits(newSplits);

        entityManager.flush();

        if (existing.getVersion() == currentVersion) {
            entityManager.lock(
                    existing,
                    LockModeType.PESSIMISTIC_FORCE_INCREMENT
            );
        }

        return toDomain(existing);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Expense> findAllByGroupId(GroupId groupId) {
        return repository.findAllByGroupIdOrderByCreatedAtDesc(
                        groupId.value()
                )
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Expense> findById(ExpenseId expenseId) {
        return repository.findById(expenseId.value())
                .map(this::toDomain);
    }

    @Override
    public void deleteById(ExpenseId expenseId) {
        repository.deleteById(expenseId.value());
    }

    private ExpenseEntity toEntity(Expense expense) {
        ExpenseEntity entity = new ExpenseEntity(
                expense.id().value(),
                expense.groupId().value(),
                expense.description(),
                expense.amount().amount(),
                expense.paidBy().value(),
                expense.createdAt()
        );

        for (ExpenseSplit split : expense.splits()) {
            ExpenseSplitEntity splitEntity = new ExpenseSplitEntity(
                    split.userId().value(),
                    split.amount().amount()
            );

            entity.addSplit(splitEntity);
        }

        return entity;
    }

    private Expense toDomain(ExpenseEntity entity) {
        return Expense.reconstitute(
                new ExpenseId(entity.getId()),
                new GroupId(entity.getGroupId()),
                entity.getDescription(),
                new Money(entity.getAmount()),
                new UserId(entity.getPaidBy()),
                entity.getSplits().stream()
                        .map(split -> new ExpenseSplit(
                                new UserId(split.getUserId()),
                                new Money(split.getAmount())
                        ))
                        .toList(),
                entity.getCreatedAt(),
                entity.getVersion()
        );
    }
}