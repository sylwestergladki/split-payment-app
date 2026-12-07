ALTER TABLE settlements
    ADD COLUMN idempotency_key UUID;

UPDATE settlements
SET idempotency_key = id
WHERE idempotency_key IS NULL;

ALTER TABLE settlements
    ALTER COLUMN idempotency_key SET NOT NULL;

ALTER TABLE settlements
    ADD CONSTRAINT uk_settlements_idempotency
        UNIQUE (group_id, from_user_id, idempotency_key);