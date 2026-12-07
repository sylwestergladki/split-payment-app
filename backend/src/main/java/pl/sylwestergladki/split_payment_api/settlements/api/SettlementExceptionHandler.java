package pl.sylwestergladki.split_payment_api.settlements.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import pl.sylwestergladki.split_payment_api.settlements.domain.exception.IdempotencyKeyConflictException;
import pl.sylwestergladki.split_payment_api.settlements.domain.exception.SettlementNotAllowedException;

@RestControllerAdvice
public class SettlementExceptionHandler {

    @ExceptionHandler(SettlementNotAllowedException.class)
    public ProblemDetail handleSettlementNotAllowed(
            SettlementNotAllowedException exception
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                exception.getMessage()
        );

        problem.setTitle("Settlement not allowed");

        return problem;
    }

    @ExceptionHandler(IdempotencyKeyConflictException.class)
    public ProblemDetail handleIdempotencyKeyConflict(
            IdempotencyKeyConflictException exception
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                exception.getMessage()
        );

        problem.setTitle("Idempotency key conflict");

        return problem;
    }
}