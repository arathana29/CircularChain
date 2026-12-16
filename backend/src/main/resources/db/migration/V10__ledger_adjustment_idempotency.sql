-- Idempotency key for administrator ledger adjustments.
-- Existing ledger rows stay unchanged. The unique index prevents a repeated
-- submission from creating a second ADJUSTMENT row.
alter table ledger_entry add column adjustment_request_id uuid;

create unique index uq_ledger_adjustment_request
    on ledger_entry(adjustment_request_id)
    where adjustment_request_id is not null;
