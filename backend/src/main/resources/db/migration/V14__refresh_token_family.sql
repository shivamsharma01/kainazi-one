-- Token family for refresh reuse detection. Existing rows become their own family.
ALTER TABLE refresh_tokens
    ADD COLUMN family_id CHAR(36) NULL AFTER user_id;

UPDATE refresh_tokens
SET family_id = id
WHERE family_id IS NULL;

ALTER TABLE refresh_tokens
    MODIFY family_id CHAR(36) NOT NULL;

ALTER TABLE refresh_tokens
    ADD KEY idx_refresh_tokens_family (family_id);
