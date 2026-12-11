-- Migration V5: Preserve horizontal Amazon SKU references (AWP_XX) directly on products
ALTER TABLE products ADD COLUMN IF NOT EXISTS amazon_skus TEXT;
