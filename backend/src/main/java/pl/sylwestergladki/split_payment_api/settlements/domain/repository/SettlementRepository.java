package pl.sylwestergladki.split_payment_api.settlements.domain.repository;

import pl.sylwestergladki.split_payment_api.settlements.domain.model.IdempotencyKey;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.Settlement;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;

import java.util.List;
import java.util.Optional;

public interface SettlementRepository {

    Settlement save(Settlement settlement);

    List<Settlement> findAllByGroupId(GroupId groupId);

    Optional<Settlement> findByGroupIdAndFromUserIdAndIdempotencyKey(
            GroupId groupId,
            UserId fromUserId,
            IdempotencyKey idempotencyKey
    );
}