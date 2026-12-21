# Results, parameters and scripts

[Home](../README.md) · [Editor shortcuts](editor.md) · [Edit rows](database.md)

## Browse by primary key

Open a table and choose **Filter**, or right-click it in Explorer. Enter each
partition key, then optional clustering columns in schema order. Use equality
on preceding clustering keys and optionally a lower and/or upper bound on
the last one. Preview the generated SELECT and values before execution.
The row limit is 1–10,000. Values use driver codecs. Enter raw text for text
columns and CQL literals for other types. No ALLOW FILTERING is added.

Search opens a separate tab with placeholders. Running it again prompts
for new values. The demo supports order_id, for example 10481.

## Results and copying

- **Search this page** matches displayed values in all columns of the current
  page, including hidden fields. It does not issue CQL.
- Click a header to sort this page. Numeric scalars sort numerically,
  other values by displayed text. **Columns** selects visible fields.
  Paging retains these choices. Running again resets them.
- Select rows and use **Copy**. Text, CSV and JSON include visible columns
  in view order. JSON requires unique names. Complex types are returned
  as display strings. CSV uses the same formula escaping as export.
- INSERT copies full rows, including hidden values, only for known table
  results. Review before executing. Ordinary INSERT can overwrite existing
  data and does not preserve write timestamps or TTL. Counters are excluded.
- Export CSV still saves the original page, independent of display filters.
- **Table tools** contains Edit rows, Generate, Import and Generate CQL.
  Row edits use the model index after sorting and filtering.

## Inspect cells

Double-click a cell or select it and press Enter. Raw text remains available
alongside formatted JSON, supported collections and a hexadecimal blob
preview (first 4096 bytes). **TTL & write time** issues a separate prepared
read with the full primary key for a live regular scalar column in a known
table result. TTL is remaining seconds. Write time is UTC. The value in the
database can change between the original read and the metadata lookup.
Keys, counters, static fields, collections and arbitrary query results
do not offer metadata lookups.

## Generate and reuse CQL

Right-click a table or use Table tools → Generate CQL. SELECT, INSERT,
UPDATE, DELETE and CREATE TABLE open in new tabs without execution. The
driver supplies live table definitions. The demo provides a sample definition.
Values are bound separately from the query text. For example, on CassViewLab

```sql
SELECT * FROM cassview_lab.orders WHERE order_id = :order_id LIMIT 20;
```

Save the template with **Favorite**. On Run, CassView asks the server to
prepare the statement, reads the parameter types, prompts for values and
binds them with the driver. Named parameters are recommended. Repeated names
share a value. Bound values are excluded from saved CQL and query history.
Parameter entry is for single statements. Use unique names for distinct
values. Use ordinary CQL literals for explicit nulls.

## Run scripts and stop waiting

Run a selection or the whole editor with Ctrl+Enter. Multiple statements
open a review dialog. Choose stop on first error (default) or continue.
The splitter preserves quoted semicolons, comments, dollar-quoted bodies
and CQL batches. USE is rejected. Select a keyspace or fully qualify names.
Mutations require Allow changes and explicit approval. Production requires
the connection name. Statements are sequential, with no automatic rollback.
Review the report for individual outcomes. Only the last successful result
remains in the grid. Script runs are not saved to query history.

### Stop a running script

**Stop** interrupts the active editor wait and prevents dispatch of remaining
script statements. Already submitted server operations may still finish.
Check the database before retrying a write. Import and generation retain
their own cancellation dialogs.
