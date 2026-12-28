# Release workflow

[Build and test](build.md) · [Verification](verification.md)

## Before publishing

1. Set the numeric version in `pom.xml` and update the changelog.
2. Run `./packaging/test-release.ps1` in PowerShell 7.4 or newer. It uses temporary packages and a simulated GitHub CLI.
3. Check that the branch workflow passes. Each runner verifies its packages against its SHA-256 manifest. Push and pull request runs do not store installers.
4. Run **Build and verify** manually in Actions to test the combined download before publishing. Manual and release runs require available artifact storage and keep the build archives for one day. Manual runs cannot publish.

## Publish a version

Publish a GitHub release in `davallop/cassview` with a tag matching the Maven version, such as `v1.0.0`. A tag push alone does not publish files. The release page will be visible to repository readers while the builds run.

After both Cassandra jobs, both installer jobs and the dependency checks pass, the release job verifies the MSI, ZIP, DEB, RPM and AppImage. It attaches these five files and both manifests, then checks the remote digests. Checksums do not provide publisher signatures.

Only the latest stable release updates the five download links and the release page link in the README on `main`. Prereleases keep the existing links. The desktop update check uses GitHub's unauthenticated latest-release endpoint. It cannot discover private releases.

## Recover from failure

Retry the failed job with the original build artifacts. Matching uploads are skipped. A different digest stops publication to avoid overwriting an existing file. Investigate the mismatch before retrying.

If branch rules or a concurrent edit block the README update, verify the uploaded assets and update the six URLs through the normal review process.
