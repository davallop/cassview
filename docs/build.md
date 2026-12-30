# Build and test

[Home](../README.md) · [Architecture](architecture.md) · [Test results](verification.md)

## Run from source

Use JDK 21 or newer and Maven 3.9. Run from the repository root.

```sh
mvn package
java -jar target/v1.0.0/app/cassview.jar
```

Keep `lib/` beside the JAR. A Maven clean removes the version's build directory,
including any local installers inside it.

## Choose a test scope

Run `mvn test` with no test variables for the offline suite.
Add only the flags needed for your environment. Use a fresh shell to avoid
carrying test settings into later runs.

| Environment variable | Effect |
| --- | --- |
| `CASSVIEW_DESKTOP_TEST=true` | Swing tests, including draft recovery. Requires a desktop or Xvfb. |
| `CASSVIEW_VAULT_TEST=true` | Creates, updates and removes temporary accounts in the actual OS keyring. |
| `CASSVIEW_TEST_HOST` | Read-only connection check on port 9042 in datacenter1. |
| `CASSVIEW_EXPECTED_CLUSTER` | Set the exact test cluster name before enabling writes. |
| `CASSVIEW_DISPOSABLE_DB=true` | Enables local DDL, data writes, cleanup and socket interruption tests. |
| `CASSVIEW_LOAD_TEST=true` | Adds a 10,000-row paging test to the disposable suite. |
| `CASSVIEW_TEST_VIEWS=true` | Exercises materialized views on a lab that supports them. |
| `CASSVIEW_TEST_ROUTINES=true` | Exercises functions and aggregates on a lab with Java functions enabled. |

**Use disposable tests only on an isolated local node at 127.0.0.1:9042.**
The host variable alone does not redirect all tests. The suite creates and
drops temporary keyspaces. See the [CI configuration](../.github/workflows/build.yml)
for an example using disposable Cassandra services.

## Test encrypted connections separately

The **secure-lab** job starts a disposable Cassandra 4.1 container on a GitHub-hosted Ubuntu runner. It generates one-day certificates, requires mutual TLS and checks role changes. The test SSH account permits only local forwarding to the loopback database. The job then exercises two temporary credentials in an isolated Linux keyring. Windows packaging runs the same vault test in Credential Manager.

The lab script is for disposable runners only. For an existing isolated lab, use the following procedure.

The transport suite expects an isolated Cassandra 4 node named
`CassViewLab4` on loopback, datacenter1, with password authentication.
Stop the plaintext lab before reusing its port. Use the disposable cassandra account.

1. Supply a short-lived certificate with IP SAN 127.0.0.1 outside JVM default trust.
   Set `CASSVIEW_LAB_CERT` to its public certificate path and inject
   `CASSVIEW_LAB_PASSWORD` into the test process.
2. For mutual TLS set `CASSVIEW_TEST_MTLS=true`, `CASSVIEW_TEST_CLIENT`
   and `CASSVIEW_TEST_CLIENT_PASSWORD` for the PKCS#12 identity.
3. For roles and tunnels follow the [transport test settings](administration.md).
4. Run `mvn -Dtest=TransportTest test`.

## Package the application

Build on the target OS from a fresh checkout. Run Maven first. Both
scripts include the launcher icon, notices and runtime and write packages
to `target/v1.0.0/dist/`. Keep previous installers outside this directory
when cleaning. Use a fresh output folder when rebuilding the same version.

| Target | Tools | Command |
| --- | --- | --- |
| Windows x64 | Eclipse Temurin JDK with JMODs, WiX and PowerShell 7 | `./packaging/windows.ps1` |
| Ubuntu amd64 | JDK, Python 3, dpkg-dev, fakeroot, rpm, curl, squashfs-tools | `bash packaging/linux.sh` |

Set `JAVA_HOME` to the Temurin JDK for Windows packaging. If the JDK archive
omits `jmods`, obtain the matching JMOD archive for the same version, build
and architecture. Verify both SHA-256 digests and place the module files in
`JAVA_HOME/jmods` so that `java.base.jmod` is directly inside it.

The MSI keeps the original Windows upgrade UUID even when the vendor changes.
Before signing, `protect-msi.ps1` marks newer versions for detection only
and blocks downgrades in both interactive and silent installs. Hosted Windows builds test the real MSI against
two synthetic related products. The fixtures have a registry marker only.
To check a workspace migration, keep the old build and run
`./packaging/test-upgrade.ps1 -Previous target/v0.14.0/app` after packaging the new version.
The script uses separate JVMs and a temporary workspace. It checks SQLite integrity, profiles, account references, settings, history, favorites and drafts. It does not use real credentials.
Use `./packaging/windows.ps1 -OutputDirectory target/recheck` to rebuild without replacing existing installers.

The ZIP contains the full app image. The DEB ships the desktop menu directories required by xdg-utils on minimal Ubuntu installations. Linux packaging downloads the AppImage
runtime, verifies its pinned SHA-256 and uses mksquashfs. To build offline
supply the same verified file via `APPIMAGE_RUNTIME`. If upstream replaces
the continuous build, review the new runtime and digest together.

Run `java packaging/Icon.java` to regenerate the PNG and multi-size ICO.

Both packaging scripts verify third-party notices in the generated image.
To repeat the check from the repository root, run
`java packaging/Notices.java <app-directory> --verify`. Point it at the
directory containing `cassview.jar`. See [notice maintenance](notice-review.md)
when changing a dependency.

GitHub Actions is disabled for this repository. The optional [workflow](../.github/workflows/build.yml) requires manual dispatch if enabled. See [local release instructions](releasing.md).

## Updates and checks

Official builds default to `davallop/cassview`. Use `mvn package "-Dcassview.repository=OWNER/REPOSITORY"` to configure the
manual release check. CI supplies the GitHub project slug. With no slug the
app makes no network request. The check contacts the public GitHub latest
release endpoint and compares numeric tags such as v1.0.0.

Run `./packaging/audit.ps1` in PowerShell 7 to compare the bundled libraries
against the [inventory](dependencies.csv). The audit checks SHA-256 digests and Maven license names, including declarations inherited from parent POMs. Use `-Repo` with a custom
Maven cache. The optional `-Scan` flag sends public Maven coordinates to
[OSV](https://osv.dev/) and fails on matches or incomplete responses.
This check excludes the JVM, OS libraries and bundled native code.

## Signing and distribution

Windows packages are unsigned. For a signed build, sign the executable
before creating the ZIP and MSI, then sign the MSI using a publisher
certificate and timestamp. Verify both signatures on a clean Windows host.
Linux release preparation should include RPM signing and a detached
signature for the checksum manifest. Keep keys outside the repository.
Regenerate all checksums after signing. No publisher keys are included.
