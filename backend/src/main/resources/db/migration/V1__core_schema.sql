CREATE TABLE users (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  email         VARCHAR(255) NOT NULL UNIQUE,
  full_name     VARCHAR(120) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  created_at    DATETIME(6)  NOT NULL
) ENGINE=InnoDB;

-- Balances are integers in minor units (paise). Never floats for money.
CREATE TABLE accounts (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id        BIGINT      NOT NULL UNIQUE,
  currency       CHAR(3)     NOT NULL DEFAULT 'INR',
  balance        BIGINT      NOT NULL DEFAULT 0,
  allow_negative BOOLEAN     NOT NULL DEFAULT FALSE,
  version        BIGINT      NOT NULL DEFAULT 0,
  created_at     DATETIME(6) NOT NULL,
  CONSTRAINT fk_accounts_user FOREIGN KEY (user_id) REFERENCES users (id),
  -- last line of defence: even a buggy code path cannot overdraw a normal account
  CONSTRAINT chk_balance_non_negative CHECK (allow_negative OR balance >= 0)
) ENGINE=InnoDB;

CREATE TABLE transfers (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  from_account_id BIGINT       NOT NULL,
  to_account_id   BIGINT       NOT NULL,
  amount          BIGINT       NOT NULL,
  currency        CHAR(3)      NOT NULL,
  reference       VARCHAR(140),
  status          VARCHAR(16)  NOT NULL,
  created_at      DATETIME(6)  NOT NULL,
  CONSTRAINT fk_transfers_from FOREIGN KEY (from_account_id) REFERENCES accounts (id),
  CONSTRAINT fk_transfers_to   FOREIGN KEY (to_account_id)   REFERENCES accounts (id),
  CONSTRAINT chk_transfer_amount CHECK (amount > 0),
  CONSTRAINT chk_transfer_distinct CHECK (from_account_id <> to_account_id),
  INDEX idx_transfers_from (from_account_id, id),
  INDEX idx_transfers_to (to_account_id, id)
) ENGINE=InnoDB;

-- Append-only, hash-chained, one chain per account.
CREATE TABLE ledger_entries (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  account_id    BIGINT      NOT NULL,
  seq           BIGINT      NOT NULL,
  transfer_id   BIGINT      NOT NULL,
  direction     VARCHAR(6)  NOT NULL,
  amount        BIGINT      NOT NULL,
  balance_after BIGINT      NOT NULL,
  prev_hash     CHAR(64)    NOT NULL,
  hash          CHAR(64)    NOT NULL,
  created_at_ms BIGINT      NOT NULL,
  CONSTRAINT fk_ledger_account  FOREIGN KEY (account_id)  REFERENCES accounts (id),
  CONSTRAINT fk_ledger_transfer FOREIGN KEY (transfer_id) REFERENCES transfers (id),
  CONSTRAINT chk_ledger_amount CHECK (amount > 0),
  UNIQUE KEY uq_ledger_account_seq (account_id, seq),
  INDEX idx_ledger_transfer (transfer_id)
) ENGINE=InnoDB;

CREATE TRIGGER ledger_no_update BEFORE UPDATE ON ledger_entries FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ledger_entries is append-only';

CREATE TRIGGER ledger_no_delete BEFORE DELETE ON ledger_entries FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ledger_entries is append-only';

CREATE TABLE idempotency_keys (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id         BIGINT       NOT NULL,
  key_value       VARCHAR(128) NOT NULL,
  request_hash    CHAR(64)     NOT NULL,
  status          VARCHAR(16)  NOT NULL,
  response_status INT          NULL,
  response_body   TEXT         NULL,
  created_at      DATETIME(6)  NOT NULL DEFAULT (UTC_TIMESTAMP(6)),
  UNIQUE KEY uq_idem_user_key (user_id, key_value),
  INDEX idx_idem_created (created_at)
) ENGINE=InnoDB;
