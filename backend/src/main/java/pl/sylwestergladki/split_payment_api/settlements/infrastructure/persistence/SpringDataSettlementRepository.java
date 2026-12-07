package pl.sylwestergladki.split_payment_api.settlements.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataSettlementRepository
        extends JpaRepository<SettlementEntity, UUID> {

        List<SettlementEntity> findAllByGroupId(UUID groupId);

        Optional<SettlementEntity> findByGroupIdAndFromUserIdAndIdempotencyKey(
                UUID groupId,
                UUID fromUserId,
                UUID idempotencyKey
        );
}