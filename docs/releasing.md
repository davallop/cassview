# Release workflow

[Build and test](build.md) · [Verification](verification.md)

## Before publishing

1. Set the numeric version in `pom.xml` and update the changelog.
2. Run `./packaging/test-release.ps1` in PowerShell 7.4 or newer. It uses temporary packages and a simulated GitHub CLI.
3. [Build and test](build.md) on Windows and Linux. Keep both SHA-256 manifests next to the five packages. Checksums do not provide publisher signatures.

## Private repository

Only a manual **Build and verify** run starts hosted jobs in a private repository. A manual run consumes runner time, checks both manifests and discards the installers. No workflow uses Actions artifacts.

For local verification without Actions, combine both builds in one folder and run these commands from the checkout in PowerShell.

```powershell
. ./packaging/release.ps1
$version=([xml](Get-Content pom.xml -Raw)).project.version
Get-PackageSet ./packages $version
```

After approval, use a published private release whose numeric tag matches the POM. From a machine with an authenticated GitHub CLI, run `./packaging/release.ps1 -Directory ./packages -PrivateTag "v$version"`. The command verifies all seven files, uploads missing ones and compares their remote digests. It does not create releases, edit the README or change visibility.

## Public repository

Publishing a GitHub release in `davallop/cassview` triggers the release jobs. A tag push alone does not publish files. After the Cassandra, transport and dependency checks pass, each platform tests its installers and attaches them directly to Releases with its manifest. The release page can show a partial set while the jobs run.

Only SHA-256 values and filenames pass between jobs. The final job checks the exact seven remote digests. Only the latest stable release updates the five download links and the release page link in the README on `main`. The desktop update check uses GitHub's unauthenticated latest-release endpoint and ignores drafts and prereleases.

## Recover from failure

Matching uploads are skipped. A different digest stops publication. A rebuild may produce different bytes. Retain the original local files and investigate mismatches before retrying. Never replace a published installer silently.

If branch rules or a concurrent edit block the README update, verify the uploaded assets and update the six URLs through the normal review process.
