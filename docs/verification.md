# Verification

[Home](../README.md) · [Run the tests](build.md)

## 1.0.0

- Both Windows launchers loaded the verified Eclipse Temurin JVM. The application JAR stayed identical across the runtime replacement.
- Ubuntu 24.04 under QEMU upgraded the DEB from 0.14.0 and preserved the sample workspace. The DEB installed with apt and the AppImage in extract-and-run mode both opened a new workspace under Xvfb. The DEB was also removed successfully. The RPM passed digest and launcher checks. Installation on Fedora remains unverified for this version.

- On Windows, 44 tests passed, including desktop and Credential Manager checks. Ten tests required additional services or database settings. Earlier Cassandra results are listed separately below.
- The ZIP and administrative MSI extraction both contained the expected application JAR and opened a fresh workspace. The 0.14.0 workspace migrated successfully. This check did not register or uninstall the MSI on the host.
- All 45 library hashes and declared licenses matched the inventory. OSV returned no matches for the submitted Maven versions. This check excludes the runtime and native libraries.

## 0.16.0

- The latest local verification passed 43 of 54 tests. Eleven required separate environments. The release checks used an isolated HTTP server, actual private prerelease metadata and an anonymous lookup. No public stable release was available.
- The 0.14.0 build created a temporary workspace. The 0.16.0 build preserved its profile, account references, settings, history, favorites and drafts. SQLite integrity passed.
- Windows used the packaged application files for this migration check. Ubuntu 24.04 under WSL used a DEB upgrade with dpkg. The DEB and AppImage both opened a fresh workspace on a virtual display. The AppImage used extract-and-run mode.
- Local SHA-256 checks passed for the MSI, ZIP, DEB, RPM and AppImage. The RPM also passed its internal digest and launcher path checks. This run did not install the MSI or test an RPM-based distribution.
- Java Access Bridge on Windows exposed the explorer connection, tabs, keyspace, editor, results and page search to a separate process. Windows Narrator remains untested.
- On Ubuntu 24.04 under WSL, Orca and the [Java ATK bridge](installation.md#orca-on-ubuntu-2404) identified the editor, schema filter and results table on a virtual display. Orca reported 12 rows and 4 columns. Opening and closing a tab preserved accessible names without an index error. We checked speech logs with a dummy output device. Audio and physical desktop sessions remain untested.
- The new release flow passed offline simulations. The previous [hosted packaging checks](https://github.com/davallop/cassview/actions/runs/52360685480) predate the change to direct uploads. No live upload was attempted with the new flow.

- [Hosted validation](https://github.com/davallop/cassview/actions/runs/52356578794) passed 50 general tests on each Cassandra version. The isolated lab passed the remaining TLS, SSH and vault tests, including role changes on Cassandra 4.1.12.
- The notice verifier rejected missing and modified supplemental files in local tests.
- Both Windows credential tests passed locally, including account isolation, password replacement and deletion.
- Desktop tests check accessible names for the editor, keyspace, results and page search. They verify keyboard bindings for Run, Find, Explorer and Results. These checks do not exercise a screen reader.

- An earlier Windows Maven run passed 42 tests with a 256 MiB test JVM heap.
- Desktop regression tests cover a schema refresh during a request, reconnect cleanup, credential prompts and page search counts.
- Offline tests cover DELETE in batches, warning redaction for private statements and eviction of pages with large warnings.
- Rendered the demo workspace on Windows in light mode at 1320 × 820 and dark mode at 990 × 610. The results toolbar switches to icons in the smaller window.
- See the [native and shaded component review](notice-review.md). Final distribution and manual accessibility checks remain open.

## 0.15.0

- [GitHub Actions](https://github.com/davallop/cassview/actions/runs/50792723953) passed with Cassandra 4.1 and 5.0, Windows and Ubuntu installers, and the dependency scan.
- Local Windows checks passed for the MSI and portable ZIP. The dependency inventory covers 45 runtime JARs.
- [Offline release tests](releasing.md) cover incomplete uploads, checksum mismatches and README updates. No release was published during these tests.

## 0.14.0 application tests

| Environment | Result |
| --- | --- |
| Windows with Cassandra 4.1.12 | 49 passed, 2 transport cases reserved for the encrypted lab |
| Windows with Cassandra 5.0.9 | 49 passed, 2 transport cases reserved for the encrypted lab |
| Cassandra 4.1.12 with authentication | 2 additional tests passed with mandatory mutual TLS, role changes and an isolated SSH forward. |

**51 distinct cases passed.** The two general runs cover the same suite. Both nodes ran in isolated WSL 2 labs.
The paging test returned 10,000 unique IDs over 101 pages on each node.
Local read times were 831 ms on 4.1 and 791 ms on 5.0. Both runs estimated
329,216 bytes of cached pages. These are individual runs, not performance targets.

### Stress and privacy checks

- Built a synthetic schema with 5,000 tables across 100 keyspaces and a shared
  512-column definition. Expanded one table and verified filtering.
- Cycled 40 tabs while keeping another session open. Checked reconnect,
  draft recovery, destructive statement detection and loss of a local socket.
- Streamed a synthetic 100,000-row CSV, stopped at row 2,500 and verified a
  complete second read. This exercises the parser, not 100,000 database writes.
- Verified redaction and the 1,000-entry cap on import error reports.
- Compared 45 bundled library hashes with the runtime inventory. OSV reported
  no advisory matches for the supplied Maven versions at review time.
  See [notice review](notice-review.md) for missing upstream documents.

### Package checks

| Package | Checks performed |
| --- | --- |
| Windows MSI | Installed 0.10.0, upgraded to 0.14.0 and verified one registration. Checked launcher and JAR hashes, profile data and SQLite integrity. Uninstalled successfully. |
| Windows ZIP | Extracted to a test directory, started with an isolated home and verified library creation. |
| Ubuntu DEB | Upgraded 0.10.0 to 0.14.0. Verified bundled launcher, GNOME Keyring, recovery, developer tools and schema UI under Xvfb. Uninstalled successfully. |
| RPM | Verified package digests and started the extracted application on Ubuntu. Native installation with dnf remains untested. |
| AppImage | Verified runtime prefix, launched with --appimage-extract-and-run and checked workspace permissions. FUSE mounting remains untested. |

Linux checks used Ubuntu 24.04 amd64 under WSL 2. AppImage and extracted RPM
created owner-only workspace directories. The Windows ZIP test requires an
existing user home folder. All five artifacts passed SHA-256 verification.

### Historical release limits

The 0.14.0 checks did not cover signing or an independent security audit.
