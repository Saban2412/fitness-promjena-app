-- UTC. A null deadline means that a trainer must restore access manually.
CREATE TABLE client_blocks (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    client_id BIGINT UNSIGNED NOT NULL,
    trainer_id BIGINT UNSIGNED NOT NULL,
    blocked_at DATETIME(3) NULL,
    blocked_until DATETIME(3) NULL,
    reason VARCHAR(255) NULL,
    released_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    KEY ix_block_owner (trainer_id,client_id,id),
    CONSTRAINT fk_block_client FOREIGN KEY (client_id) REFERENCES clients(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_block_trainer FOREIGN KEY (trainer_id) REFERENCES trainers(user_id),
    CONSTRAINT ck_block_deadline CHECK (blocked_until IS NULL OR blocked_at IS NULL OR blocked_until > blocked_at)
) ENGINE=InnoDB;

-- Existing V1 blocks have no reliable start time.
INSERT INTO client_blocks(client_id,trainer_id,blocked_until,reason)
SELECT u.id,cl.trainer_id,u.blocked_until,u.block_reason
FROM users u JOIN clients cl ON cl.user_id=u.id
WHERE u.role='CLIENT' AND u.status='BLOCKED';

ALTER TABLE workouts
    ADD COLUMN stopped_by_block_id BIGINT UNSIGNED NULL,
    ADD CONSTRAINT fk_workout_block FOREIGN KEY (stopped_by_block_id)
        REFERENCES client_blocks(id) ON DELETE SET NULL;
