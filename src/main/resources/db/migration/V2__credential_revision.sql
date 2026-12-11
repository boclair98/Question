-- Keep ordinary profile versions independent from explicit password/session revocation.
ALTER TABLE room_accounts ADD COLUMN credential_revision BIGINT NOT NULL DEFAULT 0;
ALTER TABLE room_accounts ADD CONSTRAINT ck_room_credential_revision CHECK (credential_revision >= 0);
