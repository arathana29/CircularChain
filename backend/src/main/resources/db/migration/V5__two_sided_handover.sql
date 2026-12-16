-- =====================================================================
-- V5: two-sided handover confirmation, price protection and payments.
--
-- A handover is now created when the recycler submits the final weight and
-- price (status PENDING_CONFIRMATION). The transaction completes only when the
-- collector confirms. Existing handovers were completed under the old
-- single-sided rule: they keep status COMPLETED, are flagged legacy = true and
-- do NOT get an invented collector confirmation.
-- =====================================================================

alter table lot drop constraint lot_status_ck;
alter table lot add constraint lot_status_ck
    check (status in ('DRAFT','SYNCED','MATCHED','HANDED_OVER','PENDING_CONFIRMATION',
                      'COMPLETED','REJECTED','DISPUTED'));

alter table handover add column status varchar(30) not null default 'COMPLETED';
alter table handover add column submitted_by varchar(15);
alter table handover add column submitted_at timestamptz;
alter table handover add column collector_confirmed_at timestamptz;
alter table handover add column collector_confirmed_by varchar(15);
alter table handover add column collector_rejected_at timestamptz;
alter table handover add column collector_reject_reason varchar(300);
alter table handover add column price_deviation_percent numeric(8,2);
alter table handover add column note varchar(300);
alter table handover add column legacy boolean not null default false;

-- Preserve historical handovers without inventing a collector confirmation.
update handover
   set legacy = true,
       submitted_by = confirmed_by,
       submitted_at = confirmed_at
 where legacy = false;

alter table handover add constraint handover_status_ck
    check (status in ('PENDING_CONFIRMATION','COMPLETED','REJECTED','DISPUTED'));

-- A completed NEW handover must carry both confirmations. Legacy rows are
-- exempt because the second confirmation was not collected at the time.
alter table handover add constraint handover_two_sided_ck
    check (legacy = true
           or status <> 'COMPLETED'
           or (collector_confirmed_at is not null and collector_confirmed_by is not null));

create index idx_handover_status on handover(status, submitted_at desc);
create index idx_handover_recycler_status on handover(recycler_id, status);

-- ---------------------------------------------------------------------
-- Payment records. A payment record is a claim recorded by a party, not
-- proof of bank settlement. The amount is independent of the ledger.
-- ---------------------------------------------------------------------
create table payment (
    id                      bigserial primary key,
    handover_id             bigint        not null unique references handover(id),
    mode                    varchar(20)   not null,
    status                  varchar(20)   not null default 'PENDING',
    reference               varchar(120),
    amount                  numeric(14,2) not null,
    note                    varchar(300),
    recorded_by             varchar(15),
    paid_at                 timestamptz,
    collector_confirmed_at  timestamptz,
    created_at              timestamptz   not null default now(),
    updated_at              timestamptz   not null default now(),
    constraint payment_mode_ck check (mode in ('CASH','UPI','BANK_TRANSFER')),
    constraint payment_status_ck check (status in ('PENDING','PAID','FAILED','DISPUTED')),
    constraint payment_amount_ck check (amount > 0)
);

create index idx_payment_status on payment(status, created_at desc);
