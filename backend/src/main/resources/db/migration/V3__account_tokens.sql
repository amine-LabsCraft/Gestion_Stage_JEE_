-- Migration additive. Les comptes existants gardent leur mot de passe et la version zéro.
ALTER TABLE account
  ADD COLUMN credentials_version INT NOT NULL DEFAULT 0,
  ADD COLUMN password_changed_at DATETIME(6) NULL;

CREATE TABLE account_token (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  account_id BIGINT NOT NULL,
  purpose VARCHAR(10) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  expires_at DATETIME(6) NOT NULL,
  used_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  created_by BIGINT NULL,
  CONSTRAINT ck_token_purpose CHECK (purpose IN ('INVITATION', 'RESET')),
  CONSTRAINT uq_account_token_hash UNIQUE (token_hash),
  CONSTRAINT fk_token_owner FOREIGN KEY (account_id) REFERENCES account(id) ON DELETE CASCADE,
  CONSTRAINT fk_token_creator FOREIGN KEY (created_by) REFERENCES account(id) ON DELETE SET NULL,
  INDEX ix_token_purpose (account_id, purpose, created_at),
  INDEX ix_token_expiration (expires_at)
) ENGINE=InnoDB;

-- Les liens privés ne passent jamais dans le centre de notifications.
ALTER TABLE mail_outbox
  MODIFY COLUMN notification_id BIGINT NULL,
  ADD COLUMN `sensitive` BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN account_token_id BIGINT NULL,
  ADD CONSTRAINT fk_outbox_token FOREIGN KEY (account_token_id) REFERENCES account_token(id),
  ADD CONSTRAINT uq_outbox_token UNIQUE (account_token_id),
  ADD CONSTRAINT ck_outbox_origin CHECK (
      (`sensitive` = 0 AND notification_id IS NOT NULL AND account_token_id IS NULL)
      OR (`sensitive` = 1 AND notification_id IS NULL AND account_token_id IS NOT NULL)
  );
