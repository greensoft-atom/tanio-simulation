-- Equipment in battle (step 3d, D143, D152): the uses of a life are taken out of the inventory. For a database from
-- before step 3d. schema.sql and seed.sql have both too.
-- What battles took out of the inventory (economy-and-shop.md 4.1, D143): one row per life and item, never changed.
-- Kept 60 days: longer than the 35 days in which ranking still takes a life, so the unique key stops a second take
-- even after the event inbox forgot the life.
CREATE TABLE inventory_tx (
  id             BIGINT NOT NULL AUTO_INCREMENT,
  account_id     BIGINT NOT NULL,
  item_def_id    BIGINT NOT NULL,
  delta          INT NOT NULL,                            -- minus what was taken
  missing        INT NOT NULL DEFAULT 0,                  -- used in the battle, but no longer owned (D143)
  quantity_after INT NOT NULL,
  reason         VARCHAR(24) COLLATE ascii_bin NOT NULL,  -- BATTLE_USE
  ref_id         VARCHAR(64) COLLATE ascii_bin NOT NULL,  -- BATTLE_USE: the life id
  created_at     DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_account_id_reason_ref_id_item_def_id (account_id, reason, ref_id, item_def_id),
  KEY ix_account_id_id (account_id, id),
  KEY ix_reason_created_at (reason, created_at)
);

INSERT IGNORE INTO setting (name, value, updated_at) VALUES ('battle.missing-alert', '10', NOW(3));
