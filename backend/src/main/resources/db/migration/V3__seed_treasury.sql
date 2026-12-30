-- The treasury is the counter-party for deposits so that EVERY movement of money is double-entry.
-- It is allowed to go negative; the sum of all balances in the system is therefore always 0.
INSERT INTO users (id, email, full_name, password_hash, created_at)
VALUES (1, 'treasury@ledgerpay.internal', 'LedgerPay Treasury', '!disabled', UTC_TIMESTAMP(6));

INSERT INTO accounts (id, user_id, currency, balance, allow_negative, version, created_at)
VALUES (1, 1, 'INR', 0, TRUE, 0, UTC_TIMESTAMP(6));
