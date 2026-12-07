-- Allocate ticket references atomically in PostgreSQL. Initialize after the
-- highest existing OPS-numeric reference so existing data remains unchanged.
CREATE SEQUENCE ops_ticket_number_seq START WITH 1;

SELECT setval(
    'ops_ticket_number_seq',
    COALESCE(MAX(CASE
        WHEN ticket_number ~ '^OPS-[0-9]+$'
        THEN substring(ticket_number FROM 5)::BIGINT
    END), 0) + 1,
    FALSE
)
FROM tickets;
