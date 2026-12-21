-- Seed catalog. Runs on every start (spring.sql.init.mode=always) after Hibernate creates the table.
-- Fixed ids match the stock seeded by inventory-service. ON CONFLICT makes it safe to run
-- repeatedly and from several instances starting at the same time.
INSERT INTO products (id, sku, name, description, price) VALUES
  (1, 'KB-001', 'Mechanical Keyboard', '87-key, brown switches', 89.90),
  (2, 'MS-002', 'Wireless Mouse', 'Ergonomic, 2.4 GHz', 29.50),
  (3, 'MN-003', '27" Monitor', '1440p, 144 Hz', 279.00),
  (4, 'HS-004', 'Headset', 'Noise cancelling', 119.00)
ON CONFLICT DO NOTHING;

-- Move the identity sequence past the seeded ids so POST /products doesn't collide.
SELECT setval(pg_get_serial_sequence('products', 'id'), (SELECT MAX(id) FROM products));
