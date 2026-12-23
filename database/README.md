# SalesPro database files

- `salespro.sql`: the complete schema and sample data for a new database. It drops and recreates SalesPro tables, so use it only for a fresh install or an intentional reset.
- `update-migration-v1.sql`: adds scheduled table reservations to an existing SalesPro database.
- `update-migration-v2.sql`: adds module-level permissions and default role grants. Run v1 first when applying both migrations.
- `update-migration-v3.sql`: adds the restaurant registry, links current accounts to the default restaurant, and provisions the platform `superadmin` account. Run v1, v2, then v3 on an existing installation.
- `update-migration-v4.sql`: adds restaurant ownership to operational tables and role grants, then makes category/table codes unique per restaurant. Run after v1–v3. It can be re-run safely after an interrupted application.
- `update-migration-v5.sql`: adds saved X/Y floor-plan positions for dining tables. Run after v1–v4; safe to run repeatedly and preserves existing table data.
- `update-migration-v6.sql`: adds per-item kitchen workflow states (`WAITING`, `PREPARING`, `READY`, `SERVED`) for open orders. Run after v1–v5; safe to run repeatedly.

The update migrations do not delete user accounts or reset passwords. Migration v3 assigns existing users to the default restaurant; v4 assigns existing operational rows there. Apply migrations in order to a database that needs those versions. V1–v3 are one-time upgrades; v4 and v5 check their schema changes so they can be re-run safely. For later schema changes, update `salespro.sql` for new installs and add the next numbered update migration for existing installs.
- `update-migration-v7.sql`: adds restaurant assets, promotions, shift scheduling and cash handover fields, and payment cashier attribution. Run after v1-v6; safe to run repeatedly.
- `update-migration-v8.sql`: adds tenant-scoped order event history for creation, payment, cancellation, transfer, merge and refund actions. Run after v1-v7; safe to run repeatedly.

- `update-migration-v9.sql`: adds restaurant-scoped zones and rooms for facility/table organization. Run after v1-v8; safe to run repeatedly.

For installations migrated through v9, run `database/update-migration-v10.sql` to add ingredient expiry dates and the upcoming-expiry dashboard/report fields.

For an existing database with the original sample admin hash, run `database/update-migration-v11.sql`. It repairs only that exact old hash; the sample login remains `admin` / `admin123`.

For an existing database migrated through v11, run `database/update-migration-v12.sql`. It separates payment from order completion and marks historical paid/refunded orders as already completed.
