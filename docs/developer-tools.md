# Developer tools

[Home](../README.md) · [Schema browser](administration.md) · [Sample data](test-data.md)

## Compare schemas

![Source and target definitions](screenshots/compare.png)

Use **Explorer → Compare**, or right-click a keyspace and choose **Compare
schemas**. Choose the desired source and existing target. Connections may
be on different clusters. To try the tool locally, compare Demo / store
with the synthetic store_preview target. Refresh real connections before
comparing. This reads the driver's metadata snapshot, without reading data
rows or running changes.

The grid matches objects by kind and case-sensitive name, including
function signatures. Select a row to compare both CQL definitions. Search
and **Differences only** filter the grid. Status is relative to the target.

| Status | Meaning |
| --- | --- |
| Missing | Source object is absent from target |
| Extra | Object exists only in target |
| Modified | Definitions differ |
| Equal | Normalized definitions match |

The comparison covers tables, user-defined types, indexes, views, functions
and aggregates. It excludes keyspace replication, roles and row data.
Normalization handles keyspace qualifiers, unquoted identifier case,
comments and spacing. It does not prove semantic equivalence. Option order,
server defaults and different Cassandra versions can produce differences.

## Export a migration

**Preview migration** includes the entire comparison regardless of grid
filters. **Export CQL** writes a UTF-8 file. Review the destination, versions,
permissions and dependencies before running it separately. The target
keyspace must already exist. Missing types, tables, indexes and views
are candidates for CREATE statements. A modified table can receive
ALTER TABLE ADD proposals for regular scalar columns when its primary key
matches and every existing target field remains unchanged. Review options
and other differences separately. The exporter orders dependencies,
preserves quoted literals and leaves conflicts, functions, aggregates and
extra objects as review comments. It never submits the script to Cassandra.
No automatic DROP or TRUNCATE is generated.

## Analyze CQL

[Example analysis report](screenshots/analyze.png)

Select CQL in an editor or leave the selection empty for the entire script.
Choose **Analyze**. The report numbers statements, skips non-SELECTs and
uses the active tab's keyspace and cached schema. No network request, log
entry or history record is made. Local checks look for missing partition
key restrictions, missing global LIMIT, absent WHERE, ALLOW FILTERING,
COUNT, IN and token ranges. A per-partition limit is not a global limit.
Quoted strings and comments do not trigger keyword rules.

The rules recognize direct equality and IN for individual key columns.
Tuple expressions, custom indexes, server permissions, data distribution
and execution plans are outside the analysis. Advice does not guarantee
validity or predict latency. Existing write confirmations remain in force.

## Generate sample data

See [column generators and insert safeguards](test-data.md).

![Generator selection per column](screenshots/generate.png)

## Reproduce the checks

Run `mvn -Dtest=DeveloperToolsTest test` for offline tests of the analyzer,
grid, migration planner and column rules. With the disposable database
settings in [Build and test](build.md), the integration test creates
two unique keyspaces, executes generated statements only against the test
destination, reads its schema back, checks an added column and attempts the
same conditional insert twice. The test removes both keyspaces in cleanup.
Set CASSVIEW_TEST_VIEWS=true only when the node supports creating views.
