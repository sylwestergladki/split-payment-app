package pl.sylwestergladki.split_payment_api.settlements.domain.model;

import org.junit.jupiter.api.Test;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;
import java.time.Instant;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class SettlementTest {
    private final GroupId groupId = new GroupId(UUID.randomUUID());
    private final UserId john = new UserId(UUID.randomUUID());
    private final UserId anna = new UserId(UUID.randomUUID());
    private final IdempotencyKey key = new IdempotencyKey(UUID.randomUUID());

    @Test
    void shouldCreateSettlement() {
        Settlement settlement = create();
        assertThat(settlement.id()).isNotNull();
        assertThat(settlement.groupId()).isEqualTo(groupId);
        assertThat(settlement.fromUserId()).isEqualTo(john);
        assertThat(settlement.toUserId()).isEqualTo(anna);
        assertThat(settlement.amount().amount()).isEqualByComparingTo("50.00");
        assertThat(settlement.createdAt()).isNotNull();
        assertThat(settlement.idempotencyKey()).isEqualTo(key);
    }

    @Test
    void shouldRejectSettlementToYourself() {
        assertThatThrownBy(() -> Settlement.create(groupId, john, john, Money.of("50.00"), key))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Cannot settle with yourself");
    }

    @Test
    void shouldRejectZeroAmount() {
        assertThatThrownBy(() -> Settlement.create(groupId, john, anna, Money.of("0.00"), key))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Settlement amount must be positive");
    }

    @Test
    void shouldPreserveDataWhenReconstitutingSettlement() {
        SettlementId id = SettlementId.newId();
        Instant createdAt = Instant.parse("2026-01-01T12:00:00Z");
        Settlement settlement = Settlement.reconstitute(id, groupId, john, anna, Money.of("25.50"), createdAt, key);
        assertThat(settlement.id()).isEqualTo(id);
        assertThat(settlement.groupId()).isEqualTo(groupId);
        assertThat(settlement.fromUserId()).isEqualTo(john);
        assertThat(settlement.toUserId()).isEqualTo(anna);
        assertThat(settlement.createdAt()).isEqualTo(createdAt);
        assertThat(settlement.amount().amount()).isEqualByComparingTo("25.50");
        assertThat(settlement.idempotencyKey()).isEqualTo(key);
    }

    @Test
    void shouldRejectNullIdempotencyKey() {
        assertThatThrownBy(() -> Settlement.create(groupId, john, anna, Money.of("50.00"), null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldRejectNullKeyValue() {
        assertThatThrownBy(() -> new IdempotencyKey(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldMatchIdenticalRequest() {
        assertThat(create().matchesRequest(anna, Money.of("50"))).isTrue();
    }

    @Test
    void shouldNotMatchDifferentAmount() {
        assertThat(create().matchesRequest(anna, Money.of("60.00"))).isFalse();
    }

    @Test
    void shouldNotMatchDifferentRecipient() {
        assertThat(create().matchesRequest(new UserId(UUID.randomUUID()), Money.of("50.00"))).isFalse();
    }

    private Settlement create() {
        return Settlement.create(groupId, john, anna, Money.of("50.00"), key);
    }
}