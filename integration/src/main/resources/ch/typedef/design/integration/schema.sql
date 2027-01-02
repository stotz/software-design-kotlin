-- Tables of the module integration. Runs with H2 in PostgreSQL mode, the syntax is meant for both.

-- Sender ---------------------------------------------------------------------

CREATE TABLE account (
    id       VARCHAR(34)    NOT NULL PRIMARY KEY,
    balance  NUMERIC(19, 4) NOT NULL, -- 4 decimals, because some currencies have 3
    currency VARCHAR(3)     NOT NULL
);

-- The primary key decides which attempt is the first one.
CREATE TABLE request (
    client      VARCHAR(50)   NOT NULL,
    id          VARCHAR(100)  NOT NULL,
    fingerprint VARCHAR(64)   NOT NULL,
    answer      VARCHAR(4000), -- empty only inside the first transaction
    received_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL, -- for deleting old entries
    PRIMARY KEY (client, id)
);

CREATE TABLE outbox (
    number        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, -- order of writing, not of committing
    message_id    UUID          NOT NULL UNIQUE,                   -- the receiver recognizes duplicates by it
    message_key   VARCHAR(50)   NOT NULL,                          -- order is kept per key
    type          VARCHAR(50)   NOT NULL,
    payload       VARCHAR(4000) NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    sent_at       TIMESTAMP WITH TIME ZONE,
    parked_at     TIMESTAMP WITH TIME ZONE,
    parked_reason VARCHAR(1000)
);

-- The publisher looks for the oldest unsent entry. Without this index it reads all sent ones as well.
CREATE INDEX outbox_unsent ON outbox (sent_at, parked_at, number);

-- Is an entry of the same key parked?
CREATE INDEX outbox_parked ON outbox (message_key, parked_at);

-- One row. Whoever holds its lock is the active publisher.
CREATE TABLE publisher (
    id INTEGER NOT NULL PRIMARY KEY
);
INSERT INTO publisher (id) VALUES (1);

-- Receiver. In reality a different database. ---------------------------------

-- The primary key decides which delivery is the first one.
CREATE TABLE inbox (
    receiver    VARCHAR(50) NOT NULL, -- several receivers can share the table
    message_id  UUID        NOT NULL,
    received_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL, -- for deleting old entries
    PRIMARY KEY (receiver, message_id)
);

-- No unique key on the payment on purpose. Otherwise it would hide a missing duplicate check.
CREATE TABLE statement_line (
    number     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account    VARCHAR(34)    NOT NULL,
    payment_id VARCHAR(50)    NOT NULL,
    amount     NUMERIC(19, 4) NOT NULL,
    balance    NUMERIC(19, 4) NOT NULL,
    currency   VARCHAR(3)     NOT NULL
);

-- Shows a mistake: no primary key. Used only by UnsafeInbox.
CREATE TABLE unsafe_inbox (
    receiver   VARCHAR(50) NOT NULL,
    message_id UUID        NOT NULL
);
