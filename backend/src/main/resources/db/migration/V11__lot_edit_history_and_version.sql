-- Safe collector lot editing.
-- Additive only: existing lots keep every value and start at edit_version 0.
alter table lot add column edit_version integer not null default 0;

-- Append-only history of collector lot edits. Before/after values are stored
-- as JSON text so the exact previous creation details stay available.
create table lot_edit_history (
    id                bigserial primary key,
    lot_id            bigint       not null references lot(id),
    actor_account_id  bigint,
    actor_phone       varchar(15),
    actor_role        varchar(20),
    reason            varchar(300),
    before_values     text         not null,
    after_values      text         not null,
    request_id        uuid         not null unique,
    created_at        timestamptz  not null default now()
);

create index idx_lot_edit_history_lot on lot_edit_history(lot_id, created_at desc, id desc);

create or replace function lot_edit_history_immutable() returns trigger as $$
begin
    raise exception 'lot_edit_history rows are append-only';
end;
$$ language plpgsql;

create trigger trg_lot_edit_history_immutable
    before update or delete on lot_edit_history
    for each row execute function lot_edit_history_immutable();
