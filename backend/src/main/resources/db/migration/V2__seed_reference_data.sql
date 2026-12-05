-- =====================================================================
-- CircularChain : V2 reference data
-- The six material categories. No price records are seeded here:
-- prices must always be clearly labelled SOURCED or SIMULATED, so they
-- are inserted by the demo-profile seeder (SIMULATED only).
-- =====================================================================

insert into material (code, name, description, icon, hazardous, safety_note) values
('PCB', 'PCB', 'Printed circuit boards from discarded electronics such as computers, televisions and mobile phones. Value depends on board grade and metal content.',
 'circuit-board', true,
 'Wear gloves when handling boards. Do not burn or crush boards: they contain lead, tin and brominated flame retardants. Store away from food and children.'),

('CABLE', 'Cable', 'Insulated copper or aluminium wire and cable from wiring, appliances and construction waste.',
 'cable', false,
 'Cut cables with insulated tools. Never burn insulation to recover copper, as the smoke is toxic. Keep stripped copper dry.'),

('BATTERY', 'Battery', 'Lithium-ion, lead-acid and dry-cell batteries from vehicles, inverters, laptops and phones.',
 'battery-charging', true,
 'Damaged or swollen batteries can catch fire. Never puncture, crush or open a battery. Insulate terminals, keep it cool and dry, and hand it over separately from other scrap.'),

('MOTOR', 'Motor', 'Electric motors, compressors and pumps from fans, washing machines and air conditioners.',
 'cog', false,
 'Drain oil from compressors before transport. Motors are heavy: lift with help and keep the load balanced.'),

('ALUMINIUM', 'Aluminium', 'Aluminium sheets, extrusions, can stock and castings from households and workshops.',
 'layers', false,
 'Keep sharp edges covered. Separate clean aluminium from iron fittings to get a better price.'),

('PLASTIC', 'Plastic', 'Rigid recyclable plastics such as PET bottles, HDPE containers and PP crates.',
 'recycle', false,
 'Rinse containers to remove food residue and keep plastics dry. Do not mix soft single-use film with rigid plastic.')
on conflict (code) do nothing;
