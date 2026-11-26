package pl.sylwestergladki.split_payment_api.groups.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SpringDataGroupRepository
        extends JpaRepository<GroupEntity, UUID> {

    List<GroupEntity> findDistinctByMembersUserId(UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM GroupEntity g WHERE g.id = :id")
    Optional<GroupEntity> findByIdForUpdate(@Param("id") UUID id);
}