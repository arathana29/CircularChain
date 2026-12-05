-- =====================================================================
-- CircularChain : V1 schema
-- Money and weight use NUMERIC (never float/double).
-- Timestamps use TIMESTAMPTZ.
-- =====================================================================

create table collector (
    id                  bigserial primary key,
    name                varchar(120) not null,
    phone               varchar(15)  not null unique,
    village             varchar(120),
    city                varchar(120),
    district            varchar(120),
    state               varchar(120),
    latitude            numeric(9,6),
    longitude           numeric(9,6),
    preferred_language  varchar(10)  not null default 'en',
    active              boolean      not null default true,
    created_at          timestamptz  not null default now(),
    constraint collector_lat_ck check (latitude is null or latitude between -90 and 90),
    constraint collector_lng_ck check (longitude is null or longitude between -180 and 180)
);

create table recycler (
    id                  bigserial primary key,
    name                varchar(160) not null,
    phone               varchar(15)  not null unique,
    authorization_no    varchar(80)  not null unique,
    contact_person      varchar(120),
    address             varchar(300),
    city                varchar(120),
    district            varchar(120),
    state               varchar(120),
    latitude            numeric(9,6) not null,
    longitude           numeric(9,6) not null,
    active              boolean      not null default true,
    authorized          boolean      not null default false,
    verified_at         timestamptz,
    -- Reliability is a normalised 0..1 value used by the ranking score.
    reliability         numeric(4,3) not null default 0.700,
    min_quantity_kg     numeric(10,2) not null default 0,
    created_at          timestamptz  not null default now(),
    constraint recycler_reliability_ck check (reliability >= 0 and reliability <= 1),
    constraint recycler_min_qty_ck check (min_quantity_kg >= 0)
);

create index idx_recycler_active_auth on recycler(active, authorized);

create table material (
    id           bigserial primary key,
    code         varchar(40)  not null unique,
    name         varchar(80)  not null,
    description  varchar(500),
    icon         varchar(40),
    hazardous    boolean      not null default false,
    safety_note  varchar(1000),
    active       boolean      not null default true,
    created_at   timestamptz  not null default now()
);

-- Material categories accepted by each recycler.
create table recycler_material (
    recycler_id bigint not null references recycler(id) on delete cascade,
    material_id bigint not null references material(id),
    primary key (recycler_id, material_id)
);

create table account (
    id               bigserial primary key,
    phone            varchar(15)  not null unique,
    pin_hash         varchar(100) not null,
    role             varchar(20)  not null,
    collector_id     bigint unique references collector(id),
    recycler_id      bigint unique references recycler(id),
    active           boolean      not null default true,
    failed_attempts  integer      not null default 0,
    locked_until     timestamptz,
    created_at       timestamptz  not null default now(),
    constraint account_role_ck check (role in ('COLLECTOR','RECYCLER','ADMIN')),
    constraint account_owner_ck check (
        (role = 'COLLECTOR' and collector_id is not null and recycler_id is null) or
        (role = 'RECYCLER'  and recycler_id  is not null and collector_id is null) or
        (role = 'ADMIN'     and recycler_id  is null     and collector_id is null)
    )
);

create table price_record (
    id             bigserial primary key,
    material_id    bigint        not null references material(id),
    price_per_kg   numeric(12,2) not null,
    location       varchar(160)  not null,
    kind           varchar(20)   not null,
    source         varchar(200)  not null,
    source_date    date          not null,
    created_at     timestamptz   not null default now(),
    constraint price_record_kind_ck check (kind in ('SOURCED','SIMULATED')),
    constraint price_record_price_ck check (price_per_kg > 0)
);

create index idx_price_material_source_date on price_record(material_id, source_date desc);
create index idx_price_kind on price_record(kind);

create table lot (
    id                    bigserial primary key,
    collector_id          bigint        not null references collector(id),
    -- UUID generated on the collector's phone; guarantees offline sync idempotency.
    client_uuid           uuid          not null unique,
    status                varchar(20)   not null,
    estimated_weight_kg   numeric(10,2) not null,
    latitude              numeric(9,6),
    longitude             numeric(9,6),
    address               varchar(300),
    city                  varchar(120),
    photo_path            varchar(300),
    selected_recycler_id  bigint        references recycler(id),
    notes                 varchar(500),
    created_at            timestamptz   not null default now(),
    updated_at            timestamptz   not null default now(),
    constraint lot_status_ck check (status in ('DRAFT','SYNCED','MATCHED','HANDED_OVER','COMPLETED','REJECTED')),
    constraint lot_weight_ck check (estimated_weight_kg > 0)
);

create index idx_lot_collector_created on lot(collector_id, created_at desc);
create index idx_lot_status on lot(status);
create index idx_lot_selected_recycler on lot(selected_recycler_id);

create table lot_item (
    id                    bigserial primary key,
    lot_id                bigint        not null references lot(id),
    material_id           bigint        not null references material(id),
    estimated_weight_kg   numeric(10,2) not null,
    photo_path            varchar(300),
    -- Optional AI suggestion, stored separately from the confirmed material.
    predicted_label       varchar(40),
    predicted_confidence  numeric(5,4),
    constraint lot_item_weight_ck check (estimated_weight_kg > 0)
);

create index idx_lot_item_lot on lot_item(lot_id);

create table recycler_offer (
    id            bigserial primary key,
    lot_id        bigint        not null references lot(id),
    recycler_id   bigint        not null references recycler(id),
    price_per_kg  numeric(12,2) not null,
    status        varchar(20)   not null default 'PENDING',
    note          varchar(500),
    created_at    timestamptz   not null default now(),
    constraint offer_status_ck check (status in ('PENDING','ACCEPTED','REJECTED')),
    constraint offer_price_ck check (price_per_kg > 0)
);

create index idx_offer_lot on recycler_offer(lot_id);
create index idx_offer_recycler on recycler_offer(recycler_id);

create table handover (
    id                  bigserial primary key,
    -- One handover per lot is the database-level duplicate guard.
    lot_id              bigint        not null unique references lot(id),
    recycler_id         bigint        not null references recycler(id),
    actual_weight_kg    numeric(10,2) not null,
    final_price_per_kg  numeric(12,2) not null,
    total_amount        numeric(14,2) not null,
    payment_mode        varchar(20)   not null,
    confirmed_by        varchar(15)   not null,
    confirmed_at        timestamptz   not null default now(),
    constraint handover_weight_ck check (actual_weight_kg > 0),
    constraint handover_price_ck check (final_price_per_kg > 0),
    constraint handover_total_ck check (total_amount > 0),
    constraint handover_payment_ck check (payment_mode in ('CASH','UPI','BANK_TRANSFER'))
);

create index idx_handover_recycler on handover(recycler_id, confirmed_at desc);
create index idx_handover_confirmed on handover(confirmed_at desc);

create table ledger_entry (
    id            bigserial primary key,
    handover_id   bigint        references handover(id),
    lot_id        bigint        not null references lot(id),
    collector_id  bigint        not null references collector(id),
    recycler_id   bigint        not null references recycler(id),
    entry_type    varchar(20)   not null default 'EARNING',
    amount        numeric(14,2) not null,
    description   varchar(300)  not null,
    created_at    timestamptz   not null default now(),
    constraint ledger_type_ck check (entry_type in ('EARNING','ADJUSTMENT'))
);

create index idx_ledger_collector on ledger_entry(collector_id, created_at desc);
create index idx_ledger_lot on ledger_entry(lot_id);
-- Hard database guarantee: one EARNING entry per handover.
create unique index ux_ledger_earning_per_handover
    on ledger_entry(handover_id) where entry_type = 'EARNING';

create table lot_event (
    id          bigserial primary key,
    lot_id      bigint       not null references lot(id),
    status      varchar(20)  not null,
    note        varchar(500),
    actor_role  varchar(20),
    created_at  timestamptz  not null default now()
);

create index idx_lot_event_lot on lot_event(lot_id, created_at);

-- ---------------------------------------------------------------------
-- Ledger rows are immutable. Corrections must be new ADJUSTMENT rows.
-- ---------------------------------------------------------------------
create or replace function ledger_entry_immutable() returns trigger as $$
begin
    raise exception 'ledger_entry rows are immutable; create an ADJUSTMENT entry instead';
end;
$$ language plpgsql;

create trigger trg_ledger_entry_immutable
    before update or delete on ledger_entry
    for each row execute function ledger_entry_immutable();
