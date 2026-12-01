package pl.sylwestergladki.split_payment_api.settlements.domain.service;

import pl.sylwestergladki.split_payment_api.settlements.domain.exception.SettlementNotAllowedException;
import pl.sylwestergladki.split_payment_api.settlements.domain.model.Balance;
import pl.sylwestergladki.split_payment_api.shared.domain.model.Money;

import java.math.BigDecimal;

public class SettlementValidator {

    public void validate(
            Balance senderBalance,
            Balance recipientBalance,
            Money amount
    ) {
        BigDecimal settlementAmount = amount.amount();

        if (settlementAmount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Settlement amount must be positive"
            );
        }

        if (senderBalance.amount().signum() >= 0) {
            throw new SettlementNotAllowedException(
                    "Sender has no outstanding debt"
            );
        }

        if (recipientBalance.amount().signum() <= 0) {
            throw new SettlementNotAllowedException(
                    "Recipient has no outstanding receivable"
            );
        }

        BigDecimal maximumAmount = senderBalance.amount()
                .negate()
                .min(recipientBalance.amount());

        if (settlementAmount.compareTo(maximumAmount) > 0) {
            throw new SettlementNotAllowedException(
                    "Settlement amount exceeds the maximum allowed amount"
            );
        }
    }
}