-- =====================================================================
-- V6: query indexes and the geography foundation.
--
-- Tamil Nadu districts are reference data. Official LGD district codes are
-- deliberately left NULL until they are verified against the published
-- registry: an incorrect code is worse than no code. The state uses the
-- ISO 3166-2 code IN-TN, which is stable and verified.
--
-- Existing free-text city values on collector, recycler and lot are preserved
-- untouched. New state/district columns stay nullable.
-- =====================================================================

create table state (
    id         bigserial primary key,
    code       varchar(8)   not null unique,
    name       varchar(80)  not null,
    country    varchar(60)  not null default 'India'
);

create table district (
    id         bigserial primary key,
    state_id   bigint       not null references state(id),
    code       varchar(8),
    name       varchar(120) not null,
    unique (state_id, name)
);

create unique index ux_district_code on district(code) where code is not null;

insert into state (code, name) values ('IN-TN', 'Tamil Nadu');

insert into district (state_id, name)
select s.id, d.name
  from state s
  cross join (values
        ('Ariyalur'), ('Chengalpattu'), ('Chennai'), ('Coimbatore'),
        ('Cuddalore'), ('Dharmapuri'), ('Dindigul'), ('Erode'),
        ('Kallakurichi'), ('Kancheepuram'), ('Kanyakumari'), ('Karur'),
        ('Krishnagiri'), ('Madurai'), ('Mayiladuthurai'), ('Nagapattinam'),
        ('Namakkal'), ('Nilgiris'), ('Perambalur'), ('Pudukkottai'),
        ('Ramanathapuram'), ('Ranipet'), ('Salem'), ('Sivaganga'),
        ('Tenkasi'), ('Thanjavur'), ('Theni'), ('Thoothukudi'),
        ('Tiruchirappalli'), ('Tirunelveli'), ('Tirupathur'), ('Tiruppur'),
        ('Tiruvallur'), ('Tiruvannamalai'), ('Tiruvarur'), ('Vellore'),
        ('Viluppuram'), ('Virudhunagar')
  ) as d(name)
 where s.code = 'IN-TN';

alter table lot add column district varchar(120);
alter table lot add column state varchar(120);

-- Composite indexes for the queries the application actually runs.
create index idx_lot_collector_status_created on lot(collector_id, status, created_at desc);
create index idx_lot_selected_status_created on lot(selected_recycler_id, status, created_at desc);
create index idx_ledger_collector_type_created on ledger_entry(collector_id, entry_type, created_at desc);
create index idx_offer_lot_recycler_created on recycler_offer(lot_id, recycler_id, created_at desc);
create index idx_price_lookup on price_record(material_id, kind, source_date desc);
create index idx_lot_event_lot_status on lot_event(lot_id, status);
create index idx_account_role_active on account(role, active);
