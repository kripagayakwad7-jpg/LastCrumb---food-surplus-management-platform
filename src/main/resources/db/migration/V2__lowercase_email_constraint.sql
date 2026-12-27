-- Ensure emails are strictly lowercase so A@x.com and a@x.com cannot create duplicate accounts.
UPDATE users
SET email = lower(trim(email))
WHERE email <> lower(trim(email));

ALTER TABLE users
    ADD CONSTRAINT chk_users_email_lowercase
        CHECK (email = lower(email));
