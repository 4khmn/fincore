--liquibase formatted sql

--changeset denis_akhmin:002-add-profile-indexes

CREATE INDEX idx_profiles_phone_number
    ON profiles (phone_number)
    WHERE phone_number IS NOT NULL;
