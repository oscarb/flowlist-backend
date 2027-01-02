-- Not "_service" like the others: this belongs to the infrastructure every module shares
CREATE SCHEMA common;

-- Events waiting to be sent to RabbitMQ, saved in the same transaction as the change they describe.
-- A row is deleted once RabbitMQ has the event, so the table is normally empty.
CREATE TABLE common.outbox (
    -- The order to send in
    position    bigint GENERATED ALWAYS AS IDENTITY,
    event_id    uuid NOT NULL,
    exchange    text NOT NULL,
    routing_key text NOT NULL,
    -- The registered name that tells the receiver which event it is
    event_type  text NOT NULL,
    -- JSON as text, not jsonb: it's only passed on, and jsonb would rewrite it
    payload     text NOT NULL,

    CONSTRAINT outbox_pkey PRIMARY KEY (position),
    -- Saving the same event twice is a bug
    CONSTRAINT outbox_event_id_key UNIQUE (event_id)
);
