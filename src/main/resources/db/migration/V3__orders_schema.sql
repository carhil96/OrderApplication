-- Keep Flyway history and the CDC Outbox in public. Move business tables without
-- rebuilding them so PostgreSQL preserves rows, IDs, sequences, constraints,
-- publication membership, and references by object identity.
CREATE SCHEMA orders;

ALTER TABLE public.customers SET SCHEMA orders;
ALTER TABLE public.orders SET SCHEMA orders;
