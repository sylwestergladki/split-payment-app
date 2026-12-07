package pl.sylwestergladki.split_payment_api.settlements.domain.model;

import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;

import java.time.Instant;
import java.util.Objects;

public class Settlement {

    private final SettlementId id;
    private final GroupId groupId;
    private final UserId fromUserId;
    private final UserId toUserId;
    private final Money amount;
    private final Instant createdAt;
    private final IdempotencyKey idempotencyKey;

    private Settlement(
            SettlementId id,
            GroupId groupId,
            UserId fromUserId,
            UserId toUserId,
            Money amount,
            Instant createdAt,
            IdempotencyKey idempotencyKey
    ) {
        this.id = Objects.requireNonNull(id);
        this.groupId = Objects.requireNonNull(groupId);
        this.fromUserId = Objects.requireNonNull(fromUserId);
        this.toUserId = Objects.requireNonNull(toUserId);
        this.amount = Objects.requireNonNull(amount);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);

        if (fromUserId.equals(toUserId)) {
            throw new IllegalArgumentException(
                    "Cannot settle with yourself"
            );
        }

        if (amount.amount().signum() <= 0) {
            throw new IllegalArgumentException(
                    "Settlement amount must be positive"
            );
        }
    }

    public static Settlement create(
            GroupId groupId,
            UserId fromUserId,
            UserId toUserId,
            Money amount,
            IdempotencyKey idempotencyKey
    ) {
        return new Settlement(
                SettlementId.newId(),
                groupId,
                fromUserId,
                toUserId,
                amount,
                Instant.now(),
                idempotencyKey
        );
    }

    public static Settlement reconstitute(
            SettlementId id,
            GroupId groupId,
            UserId fromUserId,
            UserId toUserId,
            Money amount,
            Instant createdAt,
            IdempotencyKey idempotencyKey
    ) {
        return new Settlement(
                id,
                groupId,
                fromUserId,
                toUserId,
                amount,
                createdAt,
                idempotencyKey
        );
    }

    public boolean matchesRequest(
            UserId toUserId,
            Money amount
    ) {
        return this.toUserId.equals(toUserId)
                && this.amount.amount()
                .compareTo(amount.amount()) == 0;
    }

    public SettlementId id() {
        return id;
    }

    public GroupId groupId() {
        return groupId;
    }

    public UserId fromUserId() {
        return fromUserId;
    }

    public UserId toUserId() {
        return toUserId;
    }

    public Money amount() {
        return amount;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public IdempotencyKey idempotencyKey() {
        return idempotencyKey;
    }
}