package pl.sylwestergladki.split_payment_api.expenses.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record UpdateExpenseRequest(

        @NotBlank
        String description,

        @NotNull
        @DecimalMin("0.01")
        BigDecimal amount,

        @NotNull
        UUID paidBy,

        @NotEmpty
        List<@NotNull UUID> participants,

        @NotNull
        @PositiveOrZero
        Long version

) {
}