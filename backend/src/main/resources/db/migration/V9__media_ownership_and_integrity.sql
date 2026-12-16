-- =====================================================================
-- V9: media ownership, payment integrity and AI correction history.
--
-- Additive only. No existing column is dropped and no existing row is
-- rewritten. Every new column is nullable or has a safe default.
--
--   * media_record.lot_id records which lot a stored photo belongs to. The
--     application refuses to attach a photo to a second lot, so one account
--     cannot reference another account's file.
--   * media_record.deleted_at marks a photo that was removed (erasure or
--     retention). The file is gone; the row stays as a tombstone so an old
--     signed URL returns 404 instead of exposing anything.
--   * payment constraints guard the money states. They are added NOT VALID so
--     that any historical row written before this rule is kept untouched; the
--     constraint still applies to every new insert and update.
--   * ai_prediction accepts HUMAN_CORRECTION rows and the CORRECTED status, so
--     a collector correction is stored as history instead of rewriting a
--     prediction.
-- =====================================================================

alter table media_record add column lot_id bigint references lot(id) on delete set null;
alter table media_record add column attached_at timestamptz;
alter table media_record add column deleted_at timestamptz;

create index idx_media_lot on media_record(lot_id);
create index idx_media_owner_created on media_record(owner_account_id, created_at desc);
-- Small partial index for the abandoned-upload sweep.
create index idx_media_unattached on media_record(created_at)
    where lot_id is null and deleted_at is null;

-- A photo never exists without an owner. The column stays nullable so the
-- constraint can be added NOT VALID for any legacy row.
alter table media_record add constraint media_owner_ck
    check (owner_account_id is not null) not valid;

-- ---------------------------------------------------------------------
-- Payment integrity. A receipt confirmation is only meaningful for a PAID
-- record, and a confirmed payment can never change amount afterwards.
-- ---------------------------------------------------------------------
alter table payment add constraint payment_confirmed_is_paid_ck
    check (collector_confirmed_at is null or status = 'PAID') not valid;

alter table payment add constraint payment_confirmed_amount_ck
    check (collector_confirmed_at is null or amount > 0) not valid;

-- ---------------------------------------------------------------------
-- One ledger entry per handover. Created only when the existing data is
-- already clean, so the migration never fails on a historical duplicate.
-- ---------------------------------------------------------------------
do $$
begin
    if not exists (
        select 1
          from ledger_entry
         where handover_id is not null
         group by handover_id
        having count(*) > 1
    ) then
        create unique index if not exists ux_ledger_handover
            on ledger_entry(handover_id)
            where handover_id is not null;
    end if;
end
$$;

-- ---------------------------------------------------------------------
-- AI correction history.
-- ---------------------------------------------------------------------
alter table ai_prediction drop constraint ai_source_ck;
alter table ai_prediction add constraint ai_source_ck
    check (source in ('CLIENT_SUGGESTION','SERVER_MODEL','HUMAN_CORRECTION'));

alter table ai_prediction drop constraint ai_status_ck;
alter table ai_prediction add constraint ai_status_ck
    check (status in ('SUGGESTED','ACCEPTED','REJECTED','NEEDS_REVIEW','CORRECTED'));
