-- V3: Delivery Estimate (F7) - optional district on addresses and immutable estimate snapshot on orders.
ALTER TABLE addresses ADD COLUMN IF NOT EXISTS district VARCHAR(120);

ALTER TABLE orders ADD COLUMN IF NOT EXISTS delivery_zone VARCHAR(40);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS estimated_delivery_days INTEGER;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS estimated_delivery_date DATE;
