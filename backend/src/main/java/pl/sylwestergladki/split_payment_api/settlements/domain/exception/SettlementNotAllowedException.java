package pl.sylwestergladki.split_payment_api.settlements.domain.exception;

public class SettlementNotAllowedException extends RuntimeException {
    public SettlementNotAllowedException(String message) {
        super(message);
    }
}
