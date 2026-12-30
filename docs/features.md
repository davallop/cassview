# Feature catalog

[Home](../README.md) · [Architecture](architecture.md) · [Verification](verification.md)

Use **Explorer** for connections and schemas. Use an **editor tab** for CQL
and results. **Table tools** works best on a table opened from Explorer.
Changing its generated query disables visual writes.

[Connections](#connections) · [Queries](#queries) · [Results](#results) · [Data changes](#data-changes) · [Schema](#schema) · [Administration](#administration) · [Settings](#settings)

## Connections

| Feature | What you can do |
| --- | --- |
| Demo | Explore sample orders, filter by order ID, try changes in memory and preview DDL. |
| Profiles | Save contact points, port, local data center, username, TLS and environment. |
| Multiple sessions | Keep clusters or accounts open side by side. Give each active profile a distinct name. |
| Environments | Mark Development, Testing, Staging or Production. Check each tab's badge before writing. |
| Passwords | Enter once, save after a successful connection, reuse, replace or forget an account in the OS vault. |
| TLS | Use JVM trust, a custom PEM or DER certificate, or a PKCS#12 client identity for mutual TLS. |
| SSH | Reach a single Cassandra node through an OpenSSH jump host. TLS is required. Choose a user, port, identity and trusted host file. |
| Reconnect | Reopen a session while keeping tabs and text. Results clear and Allow changes resets. |
| Explorer | Filter by keyspace, table or qualified name. Inspect keys, refresh metadata and toggle the sidebar. |

Advanced profiles can remember paths and SSH settings. They require manual
password entry. SSH forwarding has no multi-node failover.

[Workspace](workspace.md) · [Saved accounts](credentials.md) · [Transport setup](administration.md)

## Queries

| Feature | What you can do |
| --- | --- |
| Editor | Open multiple tabs and CQL files, save text, format, find and replace. |
| Suggestions | Complete keywords, table names and columns from cached schema metadata. |
| Execution | Run selected text or the entire editor. Choose a keyspace instead of using `USE`. |
| Consistency | Select LOCAL_ONE, ONE, QUORUM, LOCAL_QUORUM or ALL for editor queries. |
| Parameters | Prepare a single statement, enter typed values and reuse a named parameter. |
| Scripts | Review statements in order, stop at the first error or continue, then inspect individual outcomes. |
| Stop | Stop waiting and prevent the remaining script statements from being sent. Submitted work may finish. |
| Templates | Generate SELECT, INSERT, UPDATE, DELETE and CREATE TABLE in new tabs for review. |
| Analyze | Check SELECTs locally for missing keys, WHERE or LIMIT, filtering, COUNT, IN and token ranges. |
| History | Opt in to local query history, set retention or delete entries. Default retention is 30 days. |
| Favorites | Save named queries in folders, filter and reopen them without execution. |

CassView warns before running a query with ALLOW FILTERING. Analysis uses rules and cached metadata. It cannot predict execution time.
Scripts have no automatic rollback. Only the last successful result appears in the grid.

[Editor guide](editor.md) · [Scripts and parameters](productivity.md) · [Analysis](developer-tools.md)

## Results

| Feature | Scope |
| --- | --- |
| Open a table | Read up to 100 rows with a generated SELECT. |
| Filter by key | Supply the entire partition key and optional clustering keys or ranges. Preview the query and set a limit of 1–10,000 rows. |
| Navigate | Fetch the next page on demand or revisit up to five cached pages per tab. |
| Search and sort | Search the current page, sort by a column and hide or show fields. |
| Inspect | Open raw values, formatted JSON, supported collections and blob previews up to 4,096 bytes. |
| Cell metadata | Read remaining TTL and write time for supported live scalar cells using the complete primary key. |
| Copy | Copy selected rows as text, CSV or JSON using visible columns. Copy INSERT statements for supported table results, including hidden fields. |
| Export | Save the original current page as UTF-8 CSV, including columns and rows hidden by display filters. |

**Filter** queries Cassandra. **Search this page** only searches loaded values.
CSV export escapes spreadsheet formulas and is unsuitable for a full backup.

[Result controls](productivity.md) · [CSV export](import-export.md)

## Data changes

Open the destination table and choose **Table tools**.

| Tool | What you can do |
| --- | --- |
| Edit rows | Stage inserts, edits and deletes. Undo the last action, review bound values and check applied, skipped or failed changes. |
| Row values | Set TTL on supported writes and distinguish empty text from NULL. Primary keys stay fixed on edit. |
| Import | Load CSV, JSON arrays or JSON Lines. Choose CSV headers, comma, semicolon, tab or pipe separators and one of four encodings. Preview and map fields. |
| Validation | Require all key fields and validate the full file before writing. Save up to 1,000 record errors. |
| Import policy | Skip existing keys by default or upsert mapped columns. Limit concurrent requests to 1–16 and cancel pending work. |
| Generate | Preview up to 1,000 rows with a 100,000-cell cap. Set a seed and starting number for repeatable test data. |
| Column rules | Choose automatic values, constants, lists, number or date ranges, names, addresses, cities, emails, phones and products. |
| Collision checks | Detect duplicate generated keys before submission and skip existing keys with IF NOT EXISTS. |

Writes are independent. Upserts can overwrite cells. Canceling leaves completed
changes in place. Use CQL for counter tables and tables with static columns.

[Row editor](database.md) · [Import](import-export.md) · [Generator](test-data.md)

## Schema

| Object | Supported operations |
| --- | --- |
| Keyspaces | Create, change replication by data center, set durable writes and drop. |
| Tables | Design composite keys, clustering order, scalar and static columns, TTL, GC grace, compaction and compression. |
| Existing tables | Add scalar columns, drop non-key columns, change TTL or GC grace, truncate or drop. |
| User-defined types | Create with scalar fields, append a field, inspect references or drop. |
| Indexes and materialized views | Create supported single-column indexes and views, inspect definitions and drop objects. Server settings apply. |
| Functions and aggregates | Browse signatures, overloads and dependencies. Use CQL to edit definitions. |
| Schema browser | Search definitions, copy CQL and follow related objects. |
| Compare | Compare two existing keyspaces across sessions. Filter missing, extra, modified or equal objects and inspect both definitions. |
| Migration | Preview and export dependency-ordered CREATEs and compatible column additions. Review conflicts manually. |

Migration export includes the whole comparison, even when filtered. It never
runs the file. It excludes data, replication settings and roles.

[Designer](schema.md) · [Object management](administration.md) · [Comparison](developer-tools.md)

## Administration

- **Roles** lists roles and permissions, creates or drops roles, changes passwords and toggles login.
- **Grants** add or remove role membership and keyspace or table permissions. The panel cannot grant superuser status.
- **Write confirmation** requires **Allow changes** for non-SELECT editor statements. Production changes require the profile name. DROP and TRUNCATE require typing `DELETE`.
- **Authorization** stays with Cassandra. Use a least-privilege account even with confirmations enabled.

[Roles and permissions](administration.md)

## Settings

| Section | Options |
| --- | --- |
| Editor | Light, dark or system theme, editor font and size, keyboard shortcuts and manual update check. |
| Data and privacy | History retention, deletion, optional draft recovery and diagnostic logging. |
| Performance | Connection, request and schema timeouts, page size and per-tab cache budget. |

Draft recovery saves eligible text about two seconds after editing.
History, recovery and file logging default to off. SQLite is unencrypted.
Diagnostics record timestamps and categories. Review [privacy and recovery](stability.md).

**Limitations** · CassView 1.0 does not include cluster monitoring, visual
modeling or direct cross-cluster data transfers.
