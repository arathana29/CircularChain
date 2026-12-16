-- =====================================================================
-- V8: audit trail and privacy consent.
--
-- audit_event is append-only: the trigger refuses UPDATE and DELETE, so a
-- normal application operation cannot rewrite history. Only the retention job
-- removes old rows, and it is documented in docs/RETENTION.md.
-- =====================================================================

create table audit_event (
    id               bigserial primary key,
    actor_account_id bigint,
    actor_phone      varchar(15),
    actor_role       varchar(20),
    action           varchar(60)  not null,
    entity_type      varchar(40),
    entity_id        varchar(60),
    request_id       varchar(64),
    metadata         varchar(1000),
    created_at       timestamptz  not null default now()
);

create index idx_audit_created on audit_event(created_at desc);
create index idx_audit_actor on audit_event(actor_account_id, created_at desc);
create index idx_audit_action on audit_event(action, created_at desc);

create or replace function audit_event_immutable() returns trigger as $$
begin
    raise exception 'audit_event rows are append-only';
end;
$$ language plpgsql;

create trigger trg_audit_event_immutable
    before update or delete on audit_event
    for each row execute function audit_event_immutable();

create table consent_record (
    id           bigserial primary key,
    account_id   bigint      not null references account(id) on delete cascade,
    consent_type varchar(40) not null,
    version      varchar(20) not null,
    accepted     boolean     not null,
    accepted_at  timestamptz not null default now(),
    locale       varchar(10),
    ip_hash      varchar(64),
    unique (account_id, consent_type, version)
);

create index idx_consent_account on consent_record(account_id, consent_type);

create table data_request (
    id           bigserial primary key,
    account_id   bigint      not null references account(id),
    request_type varchar(20) not null,
    status       varchar(20) not null default 'RECEIVED',
    note         varchar(300),
    created_at   timestamptz not null default now(),
    completed_at timestamptz,
    constraint data_request_type_ck check (request_type in ('EXPORT','ERASURE')),
    constraint data_request_status_ck check (status in ('RECEIVED','COMPLETED','REJECTED'))
);

create index idx_data_request_account on data_request(account_id, created_at desc);
