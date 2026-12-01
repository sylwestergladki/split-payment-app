package pl.sylwestergladki.split_payment_api.settlements.application;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.Balance;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.MemberBalance;
import pl.sylwestergladki.split_payment_api.settlements.domain.service.SettlementValidator;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.Settlement;
import pl.sylwestergladki.split_payment_api.settlements.domain.repository.SettlementRepository;
import pl.sylwestergladki.split_payment_api.groups.domain.Group;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.groups.domain.exception.GroupNotFoundException;
import pl.sylwestergladki.split_payment_api.groups.domain.repository.GroupRepository;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;

import java.util.List;

@Service
public class RecordSettlementUseCase {

    private final GroupRepository groupRepository;
    private final SettlementRepository settlementRepository;
    private final CalculateGroupBalancesUseCase calculateGroupBalancesUseCase;
    private final SettlementValidator settlementValidator;

    public RecordSettlementUseCase(
            GroupRepository groupRepository,
            SettlementRepository settlementRepository,
            CalculateGroupBalancesUseCase calculateGroupBalancesUseCase
    ) {
        this.groupRepository = groupRepository;
        this.settlementRepository = settlementRepository;
        this.calculateGroupBalancesUseCase = calculateGroupBalancesUseCase;
        this.settlementValidator = new SettlementValidator();
    }

    @Transactional
    public Settlement execute(
            GroupId groupId,
            UserId fromUserId,
            UserId toUserId,
            Money amount,
            UserId requestedBy
    ) {
        Group group = groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(GroupNotFoundException::new);

        if (!group.hasMember(requestedBy)) {
            throw new GroupNotFoundException();
        }

        if (!group.hasMember(fromUserId)
                || !group.hasMember(toUserId)) {
            throw new IllegalArgumentException(
                    "Both settlement participants must belong to the group"
            );
        }

        if (!requestedBy.equals(fromUserId)) {
            throw new IllegalArgumentException(
                    "Only the sender can record a settlement"
            );
        }

        Settlement settlement = Settlement.create(
                groupId,
                fromUserId,
                toUserId,
                amount
        );

        List<MemberBalance> balances =
                calculateGroupBalancesUseCase.execute(
                        groupId,
                        requestedBy
                );

        Balance senderBalance = findBalance(
                balances,
                fromUserId
        );

        Balance recipientBalance = findBalance(
                balances,
                toUserId
        );

        settlementValidator.validate(
                senderBalance,
                recipientBalance,
                amount
        );

        return settlementRepository.save(settlement);
    }

    private Balance findBalance(
            List<MemberBalance> balances,
            UserId userId
    ) {
        return balances.stream()
                .filter(balance -> balance.userId().equals(userId))
                .findFirst()
                .map(MemberBalance::balance)
                .orElseThrow(() -> new IllegalStateException(
                        "Member balance not found"
                ));
    }
}