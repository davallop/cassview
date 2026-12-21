# Contributing to CassView

1. Read the [architecture](docs/architecture.md) and [build guide](docs/build.md).
2. Describe the user workflow, scope and test plan before coding.
3. Keep UI text and documentation in English. Preserve write confirmations,
   per-tab connection boundaries and opt-in storage.
4. Run `mvn test`. For desktop changes, also run with
   `CASSVIEW_DESKTOP_TEST=true` on a desktop or under Xvfb.
5. For Cassandra changes, use isolated 4.1 and 5.0 labs only. Never enable
   disposable writes against a shared or production server.
6. Include regression tests, updated guides, changelog notes and known limits.
   Report the OS, Java and Cassandra versions you actually tested.

For library changes, regenerate and review the runtime inventory, upstream
licenses and notices. Run the [dependency check](docs/build.md) before merging.
Do not commit data files, real queries, local paths, private keys or credentials.
See [security reporting](SECURITY.md) for private disclosures.
