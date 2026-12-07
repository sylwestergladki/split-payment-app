package pl.sylwestergladki.split_payment_api.settlements.domain.exception;

public class IdempotencyKeyConflictException extends RuntimeException {

    public IdempotencyKeyConflictException() {
        super("The idempotency key has already been used with different request data.");
    }
}