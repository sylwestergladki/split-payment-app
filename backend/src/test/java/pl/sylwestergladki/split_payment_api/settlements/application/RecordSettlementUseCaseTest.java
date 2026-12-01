package pl.sylwestergladki.split_payment_api.settlements.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import pl.sylwestergladki.split_payment_api.groups.domain.Group;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.groups.domain.exception.GroupNotFoundException;
import pl.sylwestergladki.split_payment_api.groups.domain.repository.GroupRepository;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;
import pl.sylwestergladki.split_payment_api.settlements.domain.exception.SettlementNotAllowedException;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.Balance;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.MemberBalance;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.Settlement;
import pl.sylwestergladki.split_payment_api.settlements.domain.repository.SettlementRepository;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecordSettlementUseCaseTest {

    @Mock
    private GroupRepository groupRepository;

    @Mock
    private SettlementRepository settlementRepository;

    @Mock
    private CalculateGroupBalancesUseCase calculateGroupBalancesUseCase;

    @InjectMocks
    private RecordSettlementUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new RecordSettlementUseCase(
                groupRepository,
                settlementRepository,
                calculateGroupBalancesUseCase
        );
    }

    @Test
    void shouldRecordSettlement() {
        UserId anna = new UserId(UUID.randomUUID());
        UserId john = new UserId(UUID.randomUUID());

        Group group = Group.create("Mountain trip", anna);
        group.addMember(john);

        Money amount = Money.of("50.00");

        mockGroup(group);
        mockBalances(group.id(), john, anna, "-100.00", "100.00");

        when(settlementRepository.save(any(Settlement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Settlement result = useCase.execute(
                group.id(),
                john,
                anna,
                amount,
                john
        );

        assertThat(result.groupId()).isEqualTo(group.id());
        assertThat(result.fromUserId()).isEqualTo(john);
        assertThat(result.toUserId()).isEqualTo(anna);
        assertThat(result.amount().amount())
                .isEqualByComparingTo("50.00");

        var inOrder = inOrder(
                groupRepository,
                calculateGroupBalancesUseCase,
                settlementRepository
        );

        inOrder.verify(groupRepository)
                .findByIdForUpdate(group.id());

        inOrder.verify(calculateGroupBalancesUseCase)
                .execute(group.id(), john);

        inOrder.verify(settlementRepository)
                .save(any(Settlement.class));
    }

    @Test
    void shouldRecordFullSettlement() {
        UserId anna = new UserId(UUID.randomUUID());
        UserId john = new UserId(UUID.randomUUID());

        Group group = Group.create("Mountain trip", anna);
        group.addMember(john);

        mockGroup(group);
        mockBalances(group.id(), john, anna, "-100.00", "100.00");

        when(settlementRepository.save(any(Settlement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Settlement result = useCase.execute(
                group.id(),
                john,
                anna,
                Money.of("100.00"),
                john
        );

        assertThat(result.amount().amount())
                .isEqualByComparingTo("100.00");

        verify(settlementRepository).save(any(Settlement.class));
    }

    @Test
    void shouldRejectSettlementRecordedByAnotherUser() {
        UserId anna = new UserId(UUID.randomUUID());
        UserId john = new UserId(UUID.randomUUID());

        Group group = Group.create("Mountain trip", anna);
        group.addMember(john);

        mockGroup(group);

        assertThatThrownBy(() -> useCase.execute(
                group.id(),
                john,
                anna,
                Money.of("50.00"),
                anna
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Only the sender can record a settlement");

        verifyNoInteractions(
                calculateGroupBalancesUseCase,
                settlementRepository
        );
    }

    @Test
    void shouldRejectSettlementWithUserOutsideGroup() {
        UserId anna = new UserId(UUID.randomUUID());
        UserId outsider = new UserId(UUID.randomUUID());

        Group group = Group.create("Mountain trip", anna);

        mockGroup(group);

        assertThatThrownBy(() -> useCase.execute(
                group.id(),
                anna,
                outsider,
                Money.of("50.00"),
                anna
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage(
                        "Both settlement participants must belong to the group"
                );

        verifyNoInteractions(
                calculateGroupBalancesUseCase,
                settlementRepository
        );
    }

    @Test
    void shouldRejectRequestFromUserOutsideGroup() {
        UserId anna = new UserId(UUID.randomUUID());
        UserId outsider = new UserId(UUID.randomUUID());

        Group group = Group.create("Mountain trip", anna);

        mockGroup(group);

        assertThatThrownBy(() -> useCase.execute(
                group.id(),
                outsider,
                anna,
                Money.of("50.00"),
                outsider
        ))
                .isInstanceOf(GroupNotFoundException.class);

        verifyNoInteractions(
                calculateGroupBalancesUseCase,
                settlementRepository
        );
    }

    @Test
    void shouldRejectSettlementForNonExistingGroup() {
        GroupId groupId = new GroupId(UUID.randomUUID());

        UserId anna = new UserId(UUID.randomUUID());
        UserId john = new UserId(UUID.randomUUID());

        when(groupRepository.findByIdForUpdate(groupId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(
                groupId,
                john,
                anna,
                Money.of("50.00"),
                john
        ))
                .isInstanceOf(GroupNotFoundException.class);

        verifyNoInteractions(
                calculateGroupBalancesUseCase,
                settlementRepository
        );
    }

    @Test
    void shouldRejectSettlementExceedingSenderDebt() {
        UserId anna = new UserId(UUID.randomUUID());
        UserId john = new UserId(UUID.randomUUID());

        Group group = Group.create("Mountain trip", anna);
        group.addMember(john);

        mockGroup(group);
        mockBalances(group.id(), john, anna, "-50.00", "100.00");

        assertThatThrownBy(() -> useCase.execute(
                group.id(),
                john,
                anna,
                Money.of("60.00"),
                john
        ))
                .isInstanceOf(SettlementNotAllowedException.class)
                .hasMessage("Settlement amount exceeds the maximum allowed amount");

        verifyNoInteractions(settlementRepository);
    }

    @Test
    void shouldRejectSettlementExceedingRecipientReceivable() {
        UserId anna = new UserId(UUID.randomUUID());
        UserId john = new UserId(UUID.randomUUID());

        Group group = Group.create("Mountain trip", anna);
        group.addMember(john);

        mockGroup(group);
        mockBalances(group.id(), john, anna, "-100.00", "50.00");

        assertThatThrownBy(() -> useCase.execute(
                group.id(),
                john,
                anna,
                Money.of("60.00"),
                john
        ))
                .isInstanceOf(SettlementNotAllowedException.class)
                .hasMessage("Settlement amount exceeds the maximum allowed amount");

        verifyNoInteractions(settlementRepository);
    }

    @Test
    void shouldRejectSettlementWhenSenderHasNoDebt() {
        UserId anna = new UserId(UUID.randomUUID());
        UserId john = new UserId(UUID.randomUUID());

        Group group = Group.create("Mountain trip", anna);
        group.addMember(john);

        mockGroup(group);
        mockBalances(group.id(), john, anna, "0.00", "100.00");

        assertThatThrownBy(() -> useCase.execute(
                group.id(),
                john,
                anna,
                Money.of("50.00"),
                john
        ))
                .isInstanceOf(SettlementNotAllowedException.class)
                .hasMessage("Sender has no outstanding debt");

        verifyNoInteractions(settlementRepository);
    }

    @Test
    void shouldRejectSettlementWhenRecipientHasNoReceivable() {
        UserId anna = new UserId(UUID.randomUUID());
        UserId john = new UserId(UUID.randomUUID());

        Group group = Group.create("Mountain trip", anna);
        group.addMember(john);

        mockGroup(group);
        mockBalances(group.id(), john, anna, "-100.00", "0.00");

        assertThatThrownBy(() -> useCase.execute(
                group.id(),
                john,
                anna,
                Money.of("50.00"),
                john
        ))
                .isInstanceOf(SettlementNotAllowedException.class)
                .hasMessage("Recipient has no outstanding receivable");

        verifyNoInteractions(settlementRepository);
    }

    @Test
    void shouldRejectSettlementWithSelf() {
        UserId anna = new UserId(UUID.randomUUID());

        Group group = Group.create("Mountain trip", anna);

        mockGroup(group);

        assertThatThrownBy(() -> useCase.execute(
                group.id(),
                anna,
                anna,
                Money.of("50.00"),
                anna
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Cannot settle with yourself");

        verifyNoInteractions(
                calculateGroupBalancesUseCase,
                settlementRepository
        );
    }

    private void mockGroup(Group group) {
        when(groupRepository.findByIdForUpdate(group.id()))
                .thenReturn(Optional.of(group));
    }

    private void mockBalances(
            GroupId groupId,
            UserId sender,
            UserId recipient,
            String senderBalance,
            String recipientBalance
    ) {
        when(calculateGroupBalancesUseCase.execute(groupId, sender))
                .thenReturn(List.of(
                        new MemberBalance(
                                sender,
                                new Balance(new BigDecimal(senderBalance))
                        ),
                        new MemberBalance(
                                recipient,
                                new Balance(new BigDecimal(recipientBalance))
                        )
                ));
    }
}