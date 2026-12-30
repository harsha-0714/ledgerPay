CREATE TABLE outbox_events (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  event_id       CHAR(36)    NOT NULL UNIQUE,
  aggregate_type VARCHAR(40) NOT NULL,
  aggregate_id   VARCHAR(64) NOT NULL,
  event_type     VARCHAR(60) NOT NULL,
  payload        TEXT        NOT NULL,
  status         VARCHAR(16) NOT NULL,          -- NEW | PUBLISHED
  created_at     DATETIME(6) NOT NULL,
  published_at   DATETIME(6) NULL,
  INDEX idx_outbox_status_id (status, id)
) ENGINE=InnoDB;

CREATE TABLE webhook_subscriptions (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id    BIGINT       NOT NULL,
  url        VARCHAR(500) NOT NULL,
  secret     VARCHAR(80)  NOT NULL,             -- needed in plaintext to sign payloads
  active     BOOLEAN      NOT NULL DEFAULT TRUE,
  created_at DATETIME(6)  NOT NULL,
  CONSTRAINT fk_sub_user FOREIGN KEY (user_id) REFERENCES users (id),
  INDEX idx_sub_user (user_id)
) ENGINE=InnoDB;

CREATE TABLE webhook_deliveries (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  subscription_id BIGINT       NOT NULL,
  event_id        CHAR(36)     NOT NULL,
  payload         TEXT         NOT NULL,
  status          VARCHAR(16)  NOT NULL,        -- PENDING | DELIVERED | DEAD (dead-letter)
  attempts        INT          NOT NULL DEFAULT 0,
  next_attempt_at DATETIME(6)  NOT NULL,
  last_error      VARCHAR(500) NULL,
  created_at      DATETIME(6)  NOT NULL,
  delivered_at    DATETIME(6)  NULL,
  CONSTRAINT fk_delivery_sub FOREIGN KEY (subscription_id) REFERENCES webhook_subscriptions (id) ON DELETE CASCADE,
  UNIQUE KEY uq_delivery_sub_event (subscription_id, event_id),
  INDEX idx_delivery_due (status, next_attempt_at)
) ENGINE=InnoDB;

CREATE TABLE notifications (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id    BIGINT       NOT NULL,
  event_id   CHAR(36)     NOT NULL,
  type       VARCHAR(40)  NOT NULL,
  message    VARCHAR(255) NOT NULL,
  created_at DATETIME(6)  NOT NULL,
  CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users (id),
  UNIQUE KEY uq_notif_user_event (user_id, event_id)   -- idempotent consumer
) ENGINE=InnoDB;
