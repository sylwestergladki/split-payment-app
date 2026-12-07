package pl.sylwestergladki.split_payment_api.expenses.domain.exception;

public class ExpenseVersionConflictException extends RuntimeException {

    public ExpenseVersionConflictException() {
        super("The expense has been modified. Refresh the expense and try again.");
    }
}