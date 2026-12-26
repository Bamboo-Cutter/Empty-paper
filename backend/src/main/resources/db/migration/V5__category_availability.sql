ALTER TABLE category ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
CREATE UNIQUE INDEX idx_category_normalized_name ON category (lower(trim(name)));
