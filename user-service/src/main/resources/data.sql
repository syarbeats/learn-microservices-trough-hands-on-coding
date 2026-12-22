-- Seed users. Runs on every start (spring.sql.init.mode=always) after Hibernate creates the table.
-- Fixed ids and ON CONFLICT make it safe to run repeatedly, also after a seeded user was changed.
INSERT INTO users (id, email, full_name, role, status, created_at) VALUES
  (1, 'admin@example.com', 'Shop Admin', 'ADMIN', 'ACTIVE', now()),
  (2, 'ana@example.com', 'Ana Putri', 'CUSTOMER', 'ACTIVE', now()),
  (3, 'bo@example.com', 'Bo Hansen', 'CUSTOMER', 'ACTIVE', now())
ON CONFLICT DO NOTHING;

-- Move the identity sequence past the seeded ids so POST /users doesn't collide.
SELECT setval(pg_get_serial_sequence('users', 'id'), (SELECT MAX(id) FROM users));
