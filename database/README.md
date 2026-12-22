# SalesPro database files

- `salespro.sql`: the complete schema and sample data for a new database. It drops and recreates SalesPro tables, so use it only for a fresh install or an intentional reset.
- `update-migration-v1.sql`: adds scheduled table reservations to an existing SalesPro database.
- `update-migration-v2.sql`: adds module-level permissions and default role grants. Run v1 first when applying both migrations.

The update migrations do not delete, update, or reset user accounts. Apply each migration once to a database that needs that version. For later schema changes, update `salespro.sql` for new installs and add the next numbered update migration for existing installs.
