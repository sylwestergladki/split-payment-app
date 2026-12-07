package pl.sylwestergladki.split_payment_api.expenses.infrastructure.persistence;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Entity
@Table(name = "expenses")
public class ExpenseEntity {

    @Id
    private UUID id;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "group_id", nullable = false)
    private UUID groupId;

    @Column(name = "description", nullable = false, length = 255)
    private String description;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "paid_by", nullable = false)
    private UUID paidBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(
            mappedBy = "expense",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<ExpenseSplitEntity> splits = new ArrayList<>();

    protected ExpenseEntity() {
    }

    public ExpenseEntity(
            UUID id,
            UUID groupId,
            String description,
            BigDecimal amount,
            UUID paidBy,
            Instant createdAt
    ) {
        this.id = id;
        this.groupId = groupId;
        this.description = description;
        this.amount = amount;
        this.paidBy = paidBy;
        this.createdAt = createdAt;
    }

    public void addSplit(ExpenseSplitEntity split) {
        splits.add(split);
        split.setExpense(this);
    }

    public void update(
            String description,
            BigDecimal amount,
            UUID paidBy
    ) {
        this.description = description;
        this.amount = amount;
        this.paidBy = paidBy;
    }

    public void replaceSplits(List<ExpenseSplitEntity> newSplits) {
        Map<UUID, ExpenseSplitEntity> existingByUserId =
                this.splits.stream()
                        .collect(Collectors.toMap(
                                ExpenseSplitEntity::getUserId,
                                Function.identity()
                        ));

        var newUserIds = newSplits.stream()
                .map(ExpenseSplitEntity::getUserId)
                .collect(Collectors.toSet());

        this.splits.removeIf(
                split -> !newUserIds.contains(split.getUserId())
        );

        for (ExpenseSplitEntity newSplit : newSplits) {
            ExpenseSplitEntity existing =
                    existingByUserId.get(newSplit.getUserId());

            if (existing != null) {
                existing.updateAmount(newSplit.getAmount());
            } else {
                addSplit(newSplit);
            }
        }
    }

    public UUID getId() {
        return id;
    }

    public Long getVersion() {
        return version;
    }

    public UUID getGroupId() {
        return groupId;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public UUID getPaidBy() {
        return paidBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<ExpenseSplitEntity> getSplits() {
        return splits;
    }
}