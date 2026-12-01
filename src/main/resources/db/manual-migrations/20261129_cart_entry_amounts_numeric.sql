-- Manual PostgreSQL migration for CartModel and EntryModel money fields.
-- Back up the database before running. Existing values are rounded to cents.
BEGIN;

ALTER TABLE "cart"
    ALTER COLUMN "sub_total" TYPE NUMERIC(19, 2)
    USING ROUND("sub_total"::numeric, 2);

ALTER TABLE "cart"
    ALTER COLUMN "discount" TYPE NUMERIC(19, 2)
    USING ROUND("discount"::numeric, 2);

ALTER TABLE "cart"
    ALTER COLUMN "total" TYPE NUMERIC(19, 2)
    USING ROUND("total"::numeric, 2);

ALTER TABLE "entry"
    ALTER COLUMN "total" TYPE NUMERIC(19, 2)
    USING ROUND("total"::numeric, 2);

COMMIT;
