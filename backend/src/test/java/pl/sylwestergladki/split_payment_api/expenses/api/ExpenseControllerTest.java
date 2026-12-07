
package pl.sylwestergladki.split_payment_api.expenses.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pl.sylwestergladki.split_payment_api.expenses.application.CreateExpenseUseCase;
import pl.sylwestergladki.split_payment_api.expenses.application.DeleteExpenseUseCase;
import pl.sylwestergladki.split_payment_api.expenses.application.GetGroupExpensesUseCase;
import pl.sylwestergladki.split_payment_api.expenses.application.UpdateExpenseUseCase;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.Expense;
import pl.sylwestergladki.split_payment_api.expenses.domain.model.ExpenseId;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;
import pl.sylwestergladki.split_payment_api.identity.application.FindUserIdByKeycloakSubjectUseCase;
import pl.sylwestergladki.split_payment_api.groups.domain.GroupId;
import pl.sylwestergladki.split_payment_api.groups.domain.exception.GroupNotFoundException;
import pl.sylwestergladki.split_payment_api.identity.domain.UserId;
import pl.sylwestergladki.split_payment_api.security.SecurityConfig;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ExpenseController.class)
@Import(SecurityConfig.class)
class ExpenseControllerTest {

    private static final String EXPENSES_URL =
            "/api/groups/{groupId}/expenses";

    private static final String EXPENSE_URL =
            "/api/groups/{groupId}/expenses/{expenseId}";

    private static final String KEYCLOAK_SUBJECT = "keycloak-sub";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CreateExpenseUseCase createExpenseUseCase;

    @MockitoBean
    private FindUserIdByKeycloakSubjectUseCase findUserIdUseCase;

    @MockitoBean
    private GetGroupExpensesUseCase getGroupExpensesUseCase;

    @MockitoBean
    private UpdateExpenseUseCase updateExpenseUseCase;

    @MockitoBean
    private DeleteExpenseUseCase deleteExpenseUseCase;

    @Test
    void shouldCreateExpense() throws Exception {
        UUID groupUuid = UUID.randomUUID();
        GroupId groupId = new GroupId(groupUuid);

        UserId requester = new UserId(UUID.randomUUID());
        UserId payer = new UserId(UUID.randomUUID());
        UserId participant = new UserId(UUID.randomUUID());

        Expense expense = Expense.create(
                groupId,
                "Dinner",
                Money.of("100.00"),
                payer,
                List.of(payer, participant)
        );

        when(findUserIdUseCase.execute(KEYCLOAK_SUBJECT))
                .thenReturn(requester);

        when(createExpenseUseCase.execute(
                groupId,
                "Dinner",
                Money.of("100.00"),
                payer,
                List.of(payer, participant),
                requester
        )).thenReturn(expense);

        String requestBody = """
                {
                  "description": "Dinner",
                  "amount": 100.00,
                  "paidBy": "%s",
                  "participants": ["%s", "%s"]
                }
                """.formatted(
                payer.value(),
                payer.value(),
                participant.value()
        );

        mockMvc.perform(post(EXPENSES_URL, groupUuid)
                        .with(jwt().jwt(token ->
                                token.subject(KEYCLOAK_SUBJECT)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id")
                        .value(expense.id().value().toString()))
                .andExpect(jsonPath("$.groupId")
                        .value(groupUuid.toString()))
                .andExpect(jsonPath("$.description").value("Dinner"))
                .andExpect(jsonPath("$.amount").value(100.00))
                .andExpect(jsonPath("$.paidBy")
                        .value(payer.value().toString()))
                .andExpect(jsonPath("$.splits.length()").value(2))
                .andExpect(jsonPath("$.splits[0].amount").value(50.00))
                .andExpect(jsonPath("$.splits[1].amount").value(50.00))
                .andExpect(jsonPath("$.createdAt").exists());

        verify(findUserIdUseCase).execute(KEYCLOAK_SUBJECT);

        verify(createExpenseUseCase).execute(
                groupId,
                "Dinner",
                Money.of("100.00"),
                payer,
                List.of(payer, participant),
                requester
        );
    }

    @Test
    void shouldRejectRequestWithoutAuthentication() throws Exception {
        mockMvc.perform(post(EXPENSES_URL, UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Dinner",
                                  "amount": 100.00,
                                  "paidBy": "11111111-1111-1111-1111-111111111111",
                                  "participants": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(
                findUserIdUseCase,
                createExpenseUseCase
        );
    }

    @Test
    void shouldRejectZeroAmount() throws Exception {
        mockMvc.perform(post(EXPENSES_URL, UUID.randomUUID())
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Dinner",
                                  "amount": 0,
                                  "paidBy": "11111111-1111-1111-1111-111111111111",
                                  "participants": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                findUserIdUseCase,
                createExpenseUseCase
        );
    }

    @Test
    void shouldRejectNegativeAmount() throws Exception {
        mockMvc.perform(post(EXPENSES_URL, UUID.randomUUID())
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Dinner",
                                  "amount": -100.00,
                                  "paidBy": "11111111-1111-1111-1111-111111111111",
                                  "participants": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                findUserIdUseCase,
                createExpenseUseCase
        );
    }

    @Test
    void shouldRejectEmptyParticipants() throws Exception {
        mockMvc.perform(post(EXPENSES_URL, UUID.randomUUID())
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Dinner",
                                  "amount": 100.00,
                                  "paidBy": "11111111-1111-1111-1111-111111111111",
                                  "participants": []
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                findUserIdUseCase,
                createExpenseUseCase
        );
    }

    @Test
    void shouldRejectBlankDescription() throws Exception {
        mockMvc.perform(post(EXPENSES_URL, UUID.randomUUID())
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "   ",
                                  "amount": 100.00,
                                  "paidBy": "11111111-1111-1111-1111-111111111111",
                                  "participants": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                findUserIdUseCase,
                createExpenseUseCase
        );
    }

    @Test
    void shouldRejectMissingPayer() throws Exception {
        mockMvc.perform(post(EXPENSES_URL, UUID.randomUUID())
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Dinner",
                                  "amount": 100.00,
                                  "participants": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                findUserIdUseCase,
                createExpenseUseCase
        );
    }

    @Test
    void shouldReturnNotFoundWhenUserIsNotGroupMember() throws Exception {
        UUID groupUuid = UUID.randomUUID();
        GroupId groupId = new GroupId(groupUuid);

        UserId requester = new UserId(UUID.randomUUID());
        UserId payer = new UserId(UUID.randomUUID());

        when(findUserIdUseCase.execute(KEYCLOAK_SUBJECT))
                .thenReturn(requester);

        when(createExpenseUseCase.execute(
                groupId,
                "Kolacja",
                Money.of("100.00"),
                payer,
                List.of(payer),
                requester
        )).thenThrow(new GroupNotFoundException());

        mockMvc.perform(post(EXPENSES_URL, groupUuid)
                        .with(jwt().jwt(token ->
                                token.subject(KEYCLOAK_SUBJECT)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Kolacja",
                                  "amount": 100.00,
                                  "paidBy": "%s",
                                  "participants": ["%s"]
                                }
                                """.formatted(
                                payer.value(),
                                payer.value()
                        )))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturnGroupExpenses() throws Exception {
        UUID groupUuid = UUID.randomUUID();
        GroupId groupId = new GroupId(groupUuid);

        UserId user = new UserId(UUID.randomUUID());

        Expense expense = Expense.create(
                groupId,
                "Kolacja",
                Money.of("100.00"),
                user,
                List.of(user)
        );

        when(findUserIdUseCase.execute(KEYCLOAK_SUBJECT))
                .thenReturn(user);

        when(getGroupExpensesUseCase.execute(groupId, user))
                .thenReturn(List.of(expense));

        mockMvc.perform(get(EXPENSES_URL, groupUuid)
                        .with(jwt().jwt(token ->
                                token.subject(KEYCLOAK_SUBJECT))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id")
                        .value(expense.id().value().toString()))
                .andExpect(jsonPath("$[0].groupId")
                        .value(groupUuid.toString()))
                .andExpect(jsonPath("$[0].description").value("Kolacja"))
                .andExpect(jsonPath("$[0].amount").value(100.00))
                .andExpect(jsonPath("$[0].paidBy")
                        .value(user.value().toString()))
                .andExpect(jsonPath("$[0].splits.length()").value(1));

        verify(getGroupExpensesUseCase).execute(groupId, user);
    }

    @Test
    void shouldReturnEmptyListWhenGroupHasNoExpenses() throws Exception {
        UUID groupUuid = UUID.randomUUID();
        GroupId groupId = new GroupId(groupUuid);

        UserId requester = new UserId(UUID.randomUUID());

        when(findUserIdUseCase.execute(KEYCLOAK_SUBJECT))
                .thenReturn(requester);

        when(getGroupExpensesUseCase.execute(groupId, requester))
                .thenReturn(List.of());

        mockMvc.perform(get(EXPENSES_URL, groupUuid)
                        .with(jwt().jwt(token ->
                                token.subject(KEYCLOAK_SUBJECT))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(getGroupExpensesUseCase).execute(groupId, requester);
    }

    @Test
    void shouldRejectGetExpensesWithoutAuthentication() throws Exception {
        mockMvc.perform(get(EXPENSES_URL, UUID.randomUUID()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(
                findUserIdUseCase,
                getGroupExpensesUseCase
        );
    }

    @Test
    void shouldReturnNotFoundWhenGettingExpensesForUnavailableGroup()
            throws Exception {
        UUID groupUuid = UUID.randomUUID();
        GroupId groupId = new GroupId(groupUuid);

        UserId requester = new UserId(UUID.randomUUID());

        when(findUserIdUseCase.execute(KEYCLOAK_SUBJECT))
                .thenReturn(requester);

        when(getGroupExpensesUseCase.execute(groupId, requester))
                .thenThrow(new GroupNotFoundException());

        mockMvc.perform(get(EXPENSES_URL, groupUuid)
                        .with(jwt().jwt(token ->
                                token.subject(KEYCLOAK_SUBJECT))))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldUpdateExpense() throws Exception {
        UUID groupUuid = UUID.randomUUID();
        GroupId groupId = new GroupId(groupUuid);

        UserId requester = new UserId(UUID.randomUUID());
        UserId payer = new UserId(UUID.randomUUID());
        UserId participant = new UserId(UUID.randomUUID());

        Expense updatedExpense = Expense.create(
                groupId,
                "Updated dinner",
                Money.of("150.00"),
                payer,
                List.of(payer, participant)
        );

        ExpenseId expenseId = updatedExpense.id();

        when(findUserIdUseCase.execute(KEYCLOAK_SUBJECT))
                .thenReturn(requester);

        when(updateExpenseUseCase.execute(
                groupId,
                expenseId,
                "Updated dinner",
                Money.of("150.00"),
                payer,
                List.of(payer, participant),
                0L,
                requester

        )).thenReturn(updatedExpense);

        String requestBody = """
                {
                  "description": "Updated dinner",
                  "amount": 150.00,
                  "paidBy": "%s",
                  "participants": ["%s", "%s"],
                  "version": 0
                }
                """.formatted(
                payer.value(),
                payer.value(),
                participant.value()
        );

        mockMvc.perform(put(
                        EXPENSE_URL,
                        groupUuid,
                        expenseId.value()
                )
                        .with(jwt().jwt(token ->
                                token.subject(KEYCLOAK_SUBJECT)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(expenseId.value().toString()))
                .andExpect(jsonPath("$.groupId")
                        .value(groupUuid.toString()))
                .andExpect(jsonPath("$.description")
                        .value("Updated dinner"))
                .andExpect(jsonPath("$.amount").value(150.00))
                .andExpect(jsonPath("$.paidBy")
                        .value(payer.value().toString()))
                .andExpect(jsonPath("$.splits.length()").value(2))
                .andExpect(jsonPath("$.splits[0].amount").value(75.00))
                .andExpect(jsonPath("$.splits[1].amount").value(75.00))
                .andExpect(jsonPath("$.createdAt").exists());

        verify(findUserIdUseCase).execute(KEYCLOAK_SUBJECT);

        verify(updateExpenseUseCase).execute(
                groupId,
                expenseId,
                "Updated dinner",
                Money.of("150.00"),
                payer,
                List.of(payer, participant),
                0L,
                requester
        );
    }

    @Test
    void shouldRejectUpdateWithoutAuthentication() throws Exception {
        mockMvc.perform(put(
                        EXPENSE_URL,
                        UUID.randomUUID(),
                        UUID.randomUUID()
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Updated dinner",
                                  "amount": 150.00,
                                  "paidBy": "11111111-1111-1111-1111-111111111111",
                                  "participants": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(
                findUserIdUseCase,
                updateExpenseUseCase
        );
    }

    @Test
    void shouldRejectUpdateWithZeroAmount() throws Exception {
        mockMvc.perform(put(
                        EXPENSE_URL,
                        UUID.randomUUID(),
                        UUID.randomUUID()
                )
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Updated dinner",
                                  "amount": 0,
                                  "paidBy": "11111111-1111-1111-1111-111111111111",
                                  "participants": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                findUserIdUseCase,
                updateExpenseUseCase
        );
    }

    @Test
    void shouldRejectUpdateWithBlankDescription() throws Exception {
        mockMvc.perform(put(
                        EXPENSE_URL,
                        UUID.randomUUID(),
                        UUID.randomUUID()
                )
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "   ",
                                  "amount": 150.00,
                                  "paidBy": "11111111-1111-1111-1111-111111111111",
                                  "participants": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                findUserIdUseCase,
                updateExpenseUseCase
        );
    }

    @Test
    void shouldRejectUpdateWithEmptyParticipants() throws Exception {
        mockMvc.perform(put(
                        EXPENSE_URL,
                        UUID.randomUUID(),
                        UUID.randomUUID()
                )
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Updated dinner",
                                  "amount": 150.00,
                                  "paidBy": "11111111-1111-1111-1111-111111111111",
                                  "participants": []
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                findUserIdUseCase,
                updateExpenseUseCase
        );
    }

    @Test
    void shouldRejectUpdateWithMissingPayer() throws Exception {
        mockMvc.perform(put(
                        EXPENSE_URL,
                        UUID.randomUUID(),
                        UUID.randomUUID()
                )
                        .with(jwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Updated dinner",
                                  "amount": 150.00,
                                  "participants": [
                                    "11111111-1111-1111-1111-111111111111"
                                  ]
                                }
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                findUserIdUseCase,
                updateExpenseUseCase
        );
    }

    @Test
    void shouldReturnNotFoundWhenUpdatingExpenseForUnavailableGroup()
            throws Exception {
        UUID groupUuid = UUID.randomUUID();
        UUID expenseUuid = UUID.randomUUID();

        GroupId groupId = new GroupId(groupUuid);
        ExpenseId expenseId = new ExpenseId(expenseUuid);

        UserId requester = new UserId(UUID.randomUUID());
        UserId payer = new UserId(UUID.randomUUID());

        when(findUserIdUseCase.execute(KEYCLOAK_SUBJECT))
                .thenReturn(requester);

        when(updateExpenseUseCase.execute(
                groupId,
                expenseId,
                "Updated dinner",
                Money.of("150.00"),
                payer,
                List.of(payer),
                0L,
                requester
        )).thenThrow(new GroupNotFoundException());

        mockMvc.perform(put(EXPENSE_URL, groupUuid, expenseUuid)
                        .with(jwt().jwt(token ->
                                token.subject(KEYCLOAK_SUBJECT)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "description": "Updated dinner",
                                  "amount": 150.00,
                                  "paidBy": "%s",
                                  "participants": ["%s"],
                                  "version": 0
                                }
                                """.formatted(
                                payer.value(),
                                payer.value()
                        )))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldDeleteExpense() throws Exception {
        UUID groupUuid = UUID.randomUUID();
        UUID expenseUuid = UUID.randomUUID();

        GroupId groupId = new GroupId(groupUuid);
        ExpenseId expenseId = new ExpenseId(expenseUuid);

        UserId requester = new UserId(UUID.randomUUID());

        when(findUserIdUseCase.execute(KEYCLOAK_SUBJECT))
                .thenReturn(requester);

        mockMvc.perform(delete(
                        EXPENSE_URL,
                        groupUuid,
                        expenseUuid
                )
                        .with(jwt().jwt(token ->
                                token.subject(KEYCLOAK_SUBJECT))))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(findUserIdUseCase).execute(KEYCLOAK_SUBJECT);

        verify(deleteExpenseUseCase).execute(
                groupId,
                expenseId,
                requester
        );
    }

    @Test
    void shouldRejectDeleteWithoutAuthentication() throws Exception {
        mockMvc.perform(delete(
                        EXPENSE_URL,
                        UUID.randomUUID(),
                        UUID.randomUUID()
                ))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(
                findUserIdUseCase,
                deleteExpenseUseCase
        );
    }

    @Test
    void shouldReturnNotFoundWhenDeletingExpenseForUnavailableGroup()
            throws Exception {
        UUID groupUuid = UUID.randomUUID();
        UUID expenseUuid = UUID.randomUUID();

        GroupId groupId = new GroupId(groupUuid);
        ExpenseId expenseId = new ExpenseId(expenseUuid);

        UserId requester = new UserId(UUID.randomUUID());

        when(findUserIdUseCase.execute(KEYCLOAK_SUBJECT))
                .thenReturn(requester);

        doThrow(new GroupNotFoundException())
                .when(deleteExpenseUseCase)
                .execute(groupId, expenseId, requester);

        mockMvc.perform(delete(
                        EXPENSE_URL,
                        groupUuid,
                        expenseUuid
                )
                        .with(jwt().jwt(token ->
                                token.subject(KEYCLOAK_SUBJECT))))
                .andExpect(status().isNotFound());

        verify(deleteExpenseUseCase).execute(
                groupId,
                expenseId,
                requester
        );
    }
}
