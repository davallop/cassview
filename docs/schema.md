# Design a schema

[Home](../README.md) · [Alter or drop objects](administration.md) · [Compare schemas](developer-tools.md)

## Create a keyspace

1. Select the destination connection in Explorer and choose **Keyspace**.
2. Enter each data center and replica count as `DC=replicas`. The wizard uses NetworkTopologyStrategy.
3. Check durable writes, identifiers and destination in the generated CQL.

## Create a table

1. Choose **Table** and select the target keyspace.
2. Define scalar columns. Row order determines the order of composite partition and clustering keys.
3. Set clustering order if needed. Static columns require clustering keys.
4. Review TTL, GC grace, compaction and compression against the cluster's repair and storage policies.
5. Preview the CQL. Check quoted, case-sensitive names before applying.

Demo opens the proposed DDL as text. Use CQL for collection or UDT columns,
custom replication strategies and advanced definitions.
