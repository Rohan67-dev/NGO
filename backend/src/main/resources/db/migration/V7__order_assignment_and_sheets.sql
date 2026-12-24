-- V7: Order Assignment & Google Sheets Row Tracking (F4)
ALTER TABLE orders ADD COLUMN IF NOT EXISTS assigned_to_user_id BIGINT REFERENCES users(id);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS assigned_to_name VARCHAR(255);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS assigned_to_email VARCHAR(255);
ALTER TABLE orders ADD COLUMN IF NOT EXISTS google_sheet_row_number INTEGER;
