package pl.sylwestergladki.split_payment_api.shared.api;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import pl.sylwestergladki.split_payment_api.groups.domain.exception.GroupNotFoundException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler =
            new GlobalExceptionHandler();

    @Test
    void shouldReturnNotFoundWhenGroupDoesNotExist() {
        ResponseEntity<Void> response =
                handler.handleGroupNotFound(
                        new GroupNotFoundException()
                );

        assertThat(response.getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        assertThat(response.getBody())
                .isNull();
    }

    @Test
    void shouldReturnServiceUnavailableForPessimisticLockingFailure() {
        ProblemDetail problem =
                handler.handlePessimisticLockingFailure(
                        new PessimisticLockingFailureException(
                                "Locking failure"
                        )
                );

        assertThat(problem.getStatus())
                .isEqualTo(503);

        assertThat(problem.getTitle())
                .isEqualTo("Resource temporarily unavailable");

        assertThat(problem.getDetail())
                .isEqualTo(
                        "The resource is temporarily unavailable " +
                                "due to a concurrent operation. Please try again later."
                );
    }

    @Test
    void shouldReturnServiceUnavailableWhenLockCannotBeAcquired() {
        ProblemDetail problem =
                handler.handlePessimisticLockingFailure(
                        new CannotAcquireLockException(
                                "Lock timeout exceeded"
                        )
                );

        assertThat(problem.getStatus())
                .isEqualTo(503);
    }

    @Test
    void shouldNotExposeInternalDatabaseErrorDetails() {
        ProblemDetail problem =
                handler.handlePessimisticLockingFailure(
                        new CannotAcquireLockException(
                                "Internal database error"
                        )
                );

        assertThat(problem.getDetail())
                .doesNotContain("Internal database error");
    }
}