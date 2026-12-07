package pl.sylwestergladki.split_payment_api.settlements.domain.model;

import java.util.Objects;
import java.util.UUID;

public record IdempotencyKey(UUID value){

    public IdempotencyKey{
        Objects.requireNonNull(value);
    }
}