-- =====================================================================
-- V3: recyclers declare a buying price per accepted material.
-- The ranking algorithm needs a price per kg for each recycler and
-- material; without it a recommendation cannot be calculated.
-- A null price means "category accepted, price not published yet", and
-- such a recycler is not offered as a match until a price is set.
-- =====================================================================

alter table recycler_material
    add column price_per_kg numeric(12,2);

alter table recycler_material
    add constraint recycler_material_price_ck
        check (price_per_kg is null or price_per_kg > 0);

create index idx_recycler_material_material on recycler_material(material_id);
