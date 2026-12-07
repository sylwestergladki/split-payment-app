package pl.sylwestergladki.split_payment_api.expenses.api;

import jakarta.persistence.OptimisticLockException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import pl.sylwestergladki.split_payment_api.expenses.domain.exception.ExpenseVersionConflictException;

@RestControllerAdvice(assignableTypes = ExpenseController.class)
public class ExpenseExceptionHandler {

    @ExceptionHandler({
            ExpenseVersionConflictException.class,
            OptimisticLockingFailureException.class,
            OptimisticLockException.class
    })
    public ProblemDetail handleExpenseVersionConflict() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                "The expense has been modified. Refresh the expense and try again."
        );

        problem.setTitle("Expense version conflict");

        return problem;
    }
}