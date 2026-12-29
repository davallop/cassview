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

## Publish a stable release

1. Confirm repository visibility, owner approval, the commit on main and the tag. Ensure the POM, package names and README download links agree.
2. Create a draft release for that commit. Upload the five installers and both manifests using GitHub CLI. Compare every asset digest against the local output from `Get-PackageSet` before publishing.
3. Publish the draft as a stable release. Verify the latest tag, all seven digests and the README links again. The desktop update check uses an anonymous request and cannot discover private releases.

For an existing private release, run `./packaging/release.ps1 -Directory ./packages -PrivateTag "v$version"` to verify the files and upload missing assets. This command does not create releases or change visibility.

## Recover from failure

Matching uploads are skipped. A different digest stops publication. A rebuild may produce different bytes. Retain the original local files and investigate mismatches before retrying. Never replace a published installer silently.

If branch rules or a concurrent edit block the README update, verify the uploaded assets and update the six URLs through the normal review process.
