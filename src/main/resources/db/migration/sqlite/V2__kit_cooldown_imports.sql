CREATE TABLE ${prefix}kit_cooldown_imports (
    player BLOB NOT NULL,
    kit TEXT NOT NULL,
    ends_at BIGINT NOT NULL,
    PRIMARY KEY (player, kit)
);
