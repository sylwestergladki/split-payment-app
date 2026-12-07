package pl.sylwestergladki.split_payment_api.settlements.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.identity.application.FindUserIdByKeycloakSubjectUseCase;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;
import pl.sylwestergladki.split_payment_api.security.SecurityConfig;
import pl.sylwestergladki.split_payment_api.settlements.application.GetGroupSettlementsUseCase;
import pl.sylwestergladki.split_payment_api.settlements.application.RecordSettlementUseCase;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.IdempotencyKey;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.Settlement;
import pl.sylwestergladki.split_payment_api.settlements.domain.exception.IdempotencyKeyConflictException;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;
import java.util.List;
import java.util.UUID;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(SettlementController.class)
@Import(SecurityConfig.class)
class SettlementControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockitoBean private RecordSettlementUseCase recordSettlementUseCase;
    @MockitoBean private FindUserIdByKeycloakSubjectUseCase findUserIdUseCase;
    @MockitoBean private GetGroupSettlementsUseCase getGroupSettlementsUseCase;

    private final GroupId groupId = new GroupId(UUID.randomUUID());
    private final UserId sender = new UserId(UUID.randomUUID());
    private final UserId recipient = new UserId(UUID.randomUUID());
    private final IdempotencyKey key = new IdempotencyKey(UUID.randomUUID());

    @Test
    void shouldRecordSettlement() throws Exception {
        Settlement settlement = mockSuccess();
        mockMvc.perform(validRequest())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(settlement.id().value().toString()))
                .andExpect(jsonPath("$.groupId").value(groupId.value().toString()))
                .andExpect(jsonPath("$.fromUserId").value(sender.value().toString()))
                .andExpect(jsonPath("$.toUserId").value(recipient.value().toString()))
                .andExpect(jsonPath("$.amount").value(50.00));
    }

    @Test
    void shouldReturnUnauthorizedWithoutJwt() throws Exception {
        mockMvc.perform(request("50.00").header("Idempotency-Key", key.value().toString()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(recordSettlementUseCase);
    }

    @Test
    void shouldRejectZeroAmount() throws Exception {
        mockMvc.perform(request("0").with(jwt()).header("Idempotency-Key", key.value().toString()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(recordSettlementUseCase);
    }

    @Test
    void shouldRejectMissingRecipient() throws Exception {
        mockMvc.perform(post("/api/groups/{groupId}/settlements", groupId.value())
                        .with(jwt()).header("Idempotency-Key", key.value().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":50.00}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(recordSettlementUseCase);
    }

    @Test
    void shouldReturnSettlementHistory() throws Exception {
        Settlement settlement = Settlement.create(groupId, sender, recipient, Money.of("30.00"), key);
        when(findUserIdUseCase.execute("keycloak-recipient")).thenReturn(recipient);
        when(getGroupSettlementsUseCase.execute(groupId, recipient)).thenReturn(List.of(settlement));
        mockMvc.perform(get("/api/groups/{groupId}/settlements", groupId.value())
                        .with(jwt().jwt(jwt -> jwt.subject("keycloak-recipient"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(settlement.id().value().toString()))
                .andExpect(jsonPath("$[0].fromUserId").value(sender.value().toString()))
                .andExpect(jsonPath("$[0].toUserId").value(recipient.value().toString()))
                .andExpect(jsonPath("$[0].amount").value(30.00));
    }

    @Test
    void shouldReturnServiceUnavailableWhenGroupIsLocked() throws Exception {
        mockSender();
        when(recordSettlementUseCase.execute(eq(groupId), eq(sender), eq(recipient), any(Money.class), eq(key), eq(sender)))
                .thenThrow(new CannotAcquireLockException("Internal PostgreSQL lock timeout error"));
        mockMvc.perform(validRequest())
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.title").value("Resource temporarily unavailable"))
                .andExpect(jsonPath("$.detail").value("The resource is temporarily unavailable " +
                        "due to a concurrent operation. Please try again later."))
                .andExpect(content().string(not(containsString("Internal PostgreSQL lock timeout error"))));
    }

    @Test
    void shouldRejectMissingIdempotencyKey() throws Exception {
        mockMvc.perform(request("50.00").with(jwt())).andExpect(status().isBadRequest());
        verifyNoInteractions(recordSettlementUseCase);
    }

    @Test
    void shouldRejectInvalidIdempotencyKey() throws Exception {
        mockMvc.perform(request("50.00").with(jwt()).header("Idempotency-Key", "invalid"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(recordSettlementUseCase);
    }

    @Test
    void shouldRejectEmptyIdempotencyKey() throws Exception {
        mockMvc.perform(request("50.00").with(jwt()).header("Idempotency-Key", ""))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(recordSettlementUseCase);
    }

    @Test
    void shouldReturnConflictForReusedKeyWithDifferentData() throws Exception {
        mockSender();
        when(recordSettlementUseCase.execute(eq(groupId), eq(sender), eq(recipient), any(Money.class), eq(key), eq(sender)))
                .thenThrow(new IdempotencyKeyConflictException());
        mockMvc.perform(validRequest())
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Idempotency key conflict"))
                .andExpect(jsonPath("$.detail").value("The idempotency key has already been used with different request data."));
    }

    @Test
    void shouldReturnSameResponseForRepeatedRequest() throws Exception {
        Settlement settlement = mockSuccess();
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(validRequest()).andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(settlement.id().value().toString()));
        }
        verify(recordSettlementUseCase, times(2)).execute(eq(groupId), eq(sender), eq(recipient),
                any(Money.class), eq(key), eq(sender));
    }

    private void mockSender() {
        when(findUserIdUseCase.execute("keycloak-sender")).thenReturn(sender);
    }

    private Settlement mockSuccess() {
        mockSender();
        Settlement settlement = Settlement.create(groupId, sender, recipient, Money.of("50.00"), key);
        when(recordSettlementUseCase.execute(eq(groupId), eq(sender), eq(recipient),
                argThat(money -> money != null && money.amount().compareTo(new java.math.BigDecimal("50.00")) == 0),
                eq(key), eq(sender))).thenReturn(settlement);
        return settlement;
    }

    private MockHttpServletRequestBuilder request(String amount) {
        return post("/api/groups/{groupId}/settlements", groupId.value())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"toUserId\":\"%s\",\"amount\":%s}".formatted(recipient.value(), amount));
    }

    private MockHttpServletRequestBuilder validRequest() {
        return request("50.00").header("Idempotency-Key", key.value().toString())
                .with(jwt().jwt(jwt -> jwt.subject("keycloak-sender")));
    }
}