# Generate test data

[Home](../README.md) · [Column preview](screenshots/generate.png) · [Edit rows](database.md)

Double-click a table and select **Table tools → Generate** above the results. The default
creates a preview of ten rows starting at 1 with seed 42. A fixed seed and
the same schema, column order and first number reproduce a preview. The
first number controls sequential keys and dates. A different seed alone
does not move the range of integer keys.

## Column generators

Click the **Generator** cell on each row to select an option compatible
with its type.

**Auto** selects values based on the column type and name. A **Constant** uses
raw text for strings and driver CQL literals for other types. **Choices**
selects from comma-separated text without empty entries. Text columns also
support synthetic first, last and full names, street addresses, cities,
email addresses, phone numbers and product names. Values are synthetic
and drawn independently per column. Emails use example.invalid.

**Number range** uses inclusive endpoints. Integers must fit the column
type and a signed 64-bit value. Decimal bounds accept up to two fractional
digits and must fit a signed 64-bit value after scaling by 100. **Date range**
uses ISO dates and includes both days. Timestamps cover those UTC days.
The same schema, rules, row count, first number and seed reproduce values.
Random keys can collide. Prefer Auto for the primary key. Rules are local
to the current dialog and retained when going back from preview.

## Validation and writes

The preview includes every row, up to 1,000 rows and 100,000 cells. CassView
uses schema types, simple column-name rules and driver codecs. Supported
scalar types include text, numbers, booleans, UUIDs, temporal values, inet
and blobs. Unsupported types, counters, static columns, out-of-range values
and duplicate generated keys stop preview. Review the data against your
application's constraints.

## Insert the preview

Review the destination and confirm before inserting. Production additionally
requires typing the profile name. The driver binds each row to an INSERT IF
NOT EXISTS. Rows with existing keys are skipped. Writes run individually.
Cancel stops new writes. The first error stops the batch. Check unconfirmed
rows before retrying. There is no rollback. The generated table view reloads
its first page, which may omit new rows. Demo only modifies in-memory data.
