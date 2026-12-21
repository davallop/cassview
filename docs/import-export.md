# Import and export

[Home](../README.md) · [Edit rows](database.md) · [Sample file](examples/orders.csv)

## Choose a file and map columns

Double-click the destination table and choose Table tools → Import. The first ten records
supply source names and a preview. Map all key components. Unmapped fields
are omitted. Missing mapped fields fail validation. CSV supports optional
headers, delimiters and UTF-8, UTF-16, ISO-8859-1 or Windows-1252 encoding. JSON accepts an array of flat objects
or a stream of objects (JSON Lines). Use strings in CQL literal syntax for
complex values. JSON null is explicit. Empty strings can become null.

## Validate before writing

Try [sample orders](examples/orders.csv) in Demo. The first full pass
parses mapped values with driver codecs. Any invalid
record blocks the write pass. Keep the source unchanged until completion.
After confirmation the file is read again. A size or modification time
change between passes stops the import.

## Choose how to handle existing rows

IF NOT EXISTS is the default.
Upsert overwrites mapped values and can delete cells when binding null.
Duplicate keys with parallel upsert have no guaranteed order. Choose one
request at a time when order matters. Each request is independent.

## Track progress and errors

Choose between 1 and 16 concurrent writes.
Cancel stops scheduling and waits for in-flight requests. Results include
skips and failures. The first 1,000 record errors may be saved to a new
text file. A structural parse error stops processing. A partially written
import cannot be rolled back. The table reloads its first page after the
write pass. Newly inserted keys may fall outside this page.

## Export a page

Export CSV writes the current page in UTF-8. Formula-like values are prefixed
with an apostrophe for spreadsheet viewing. This is not a lossless backup.
