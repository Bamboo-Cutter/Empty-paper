-- Local MVP storage. Replace the payload with object storage after provisioning S3.
ALTER TABLE item_image ADD COLUMN jpeg BYTEA NOT NULL;
CREATE TABLE enquiry (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_id BIGINT NOT NULL REFERENCES item(id),
    buyer_id BIGINT NOT NULL REFERENCES app_user(id),
    sender_id BIGINT NOT NULL REFERENCES app_user(id),
    body VARCHAR(1000) NOT NULL CHECK (length(trim(body)) > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_enquiry_thread ON enquiry(item_id, buyer_id, id DESC);
CREATE INDEX idx_enquiry_buyer ON enquiry(buyer_id, id DESC);
