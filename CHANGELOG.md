# Changelog

## 0.16.0 · In development

- Verify both platform manifests without storing installers in GitHub Actions. Support direct uploads to an existing release.
- Check workspace upgrades, improve connection form accessibility and clarify GitHub update messages.
- Keep the latest query tab name available to screen readers while the tab closes.
- Include libffi and AppImage runtime notices.

- Stop Windows MSI installation when a newer version is present.
- Bundle upstream notices for 31 JARs and verify their contents in packaged builds.
- Test mutual TLS, roles, SSH forwarding and operating system credential stores on hosted runners.

- Require typed confirmation for DELETE, including batches and row edits.
- Repeat the unencrypted credential warning on reconnect and hide private statement warnings.
- Preserve the active keyspace during requests and reset stale results after schema changes.
- Count headers and server warnings in the page cache budget.
- Check inherited Maven license declarations against the dependency inventory.

## 0.15.0 · Release preparation

- Include desktop menu directories in the DEB for minimal Ubuntu installations.
- Read package paths from Maven and configure the official update repository.
- Verify release assets before attaching them and keep README downloads on the latest stable build.
- Update the Cassandra driver, FlatLaf, JUnit, build plugins and GitHub Actions.

## 0.14.0 · Release preparation

- Added launcher icons and Windows ZIP, Linux RPM and AppImage builds.
- Added a manual update check in Settings for builds configured with a GitHub repository.
- Deferred column allocation in Explorer, improved compact toolbars and added query progress.
- Restricted local storage on POSIX systems and removed raw exceptions from saved import reports.
- Added load, cancellation and release checks, dependency verification and contributor templates.
- Adopted Apache License 2.0 for CassView code.

## 0.10.0

Added reconnection, draft recovery, diagnostics, timeouts and bounded page caching.

## 0.9.0

Added schema comparison, migration scripts, local analysis and column generation rules.

## 0.8.x

Added schema administration, roles, permissions, SSH and mutual TLS.

## Earlier previews

Introduced the workspace, editor, import and export, saved accounts, generator,
typed filters, cell metadata, prepared statements and script execution.
