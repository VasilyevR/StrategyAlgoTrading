ALTER TABLE users RENAME COLUMN email TO login;

CREATE UNIQUE INDEX uq_users_login_normalized ON users (LOWER(BTRIM(login)));
