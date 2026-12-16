-- =====================================================================
-- V7: private media metadata and the AI prediction foundation.
--
--   * media_record makes every stored image traceable (owner, size, hash,
--     dimensions). Files are no longer served from a public directory: the
--     application issues short-lived signed URLs.
--   * ai_prediction keeps an immutable history of every prediction. A
--     prediction is never authoritative and never overwrites the
--     collector-confirmed material. Human verification is recorded separately
--     on lot_item.
-- =====================================================================

create table media_record (
    id                bigserial primary key,
    storage_path      varchar(300) not null unique,
    owner_account_id  bigint references account(id),
    folder            varchar(40)  not null,
    content_type      varchar(60)  not null,
    byte_size         bigint       not null,
    width             integer,
    height            integer,
    content_hash      varchar(64)  not null,
    created_at        timestamptz  not null default now(),
    constraint media_size_ck check (byte_size > 0)
);

create index idx_media_owner on media_record(owner_account_id, created_at desc);
create index idx_media_hash on media_record(content_hash);
create index idx_media_orphan on media_record(created_at) where storage_path is not null;

alter table lot_item add column verified boolean not null default false;
alter table lot_item add column verified_by varchar(15);
alter table lot_item add column verified_at timestamptz;

create table ai_prediction (
    id            bigserial primary key,
    lot_item_id   bigint       not null references lot_item(id) on delete cascade,
    label         varchar(40),
    confidence    numeric(5,4),
    model_name    varchar(80)  not null,
    model_version varchar(40),
    inference_id  varchar(80),
    source        varchar(30)  not null,
    status        varchar(20)  not null default 'SUGGESTED',
    reviewed_by   varchar(15),
    reviewed_at   timestamptz,
    created_at    timestamptz  not null default now(),
    constraint ai_source_ck check (source in ('CLIENT_SUGGESTION','SERVER_MODEL')),
    constraint ai_status_ck check (status in ('SUGGESTED','ACCEPTED','REJECTED','NEEDS_REVIEW')),
    constraint ai_confidence_ck check (confidence is null or (confidence >= 0 and confidence <= 1))
);

create index idx_ai_prediction_item on ai_prediction(lot_item_id, created_at desc);
create index idx_ai_prediction_model on ai_prediction(model_name, model_version);
