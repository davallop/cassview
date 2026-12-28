# Offline tests use synthetic files and never contact GitHub.
$ErrorActionPreference='Stop'
. "$PSScriptRoot/release.ps1"
function Assert-Rejected([scriptblock]$Operation,[string]$Expected) {
    try { & $Operation | Out-Null }
    catch {if($_.Exception.Message -like $Expected){return};throw}
    throw "Expected an error matching $Expected"
}
$dir=[IO.Directory]::CreateTempSubdirectory("cassview-check-")
try {
    $version=([xml](Get-Content "$PSScriptRoot/../pom.xml" -Raw)).project.version
    $formats=@{
        windows=@("CassView-$version.msi","CassView-$version-windows-x64.zip")
        linux=@("cassview_${version}_amd64.deb","cassview-$version-1.x86_64.rpm","CassView-$version-x86_64.AppImage")
    }
    foreach($platform in $formats.Keys){
        $lines=foreach($name in $formats[$platform]){
            $file=Join-Path $dir.FullName $name
            Set-Content -LiteralPath $file -Value "Synthetic $name"
            $prefix=if($platform -eq 'linux'){'./'}else{''}
            "$((Get-FileHash $file).Hash.ToLowerInvariant())  $prefix$name"
        }
        Set-Content (Join-Path $dir.FullName "SHA256SUMS-$platform") $lines
    }
    $hashes=Get-PackageSet $dir.FullName $version
    if($hashes.Count -ne 7){throw 'Missing assets'}
    foreach($os in 'Windows','Linux'){
        $subset=Get-PackageSet $dir.FullName $version -Platforms $os
        if($subset.Count -ne ($formats[$os].Count+1)){throw "Wrong package count for $os"}
    }
    $remote=@(foreach($name in $hashes.Keys){
        [pscustomobject]@{name=$name;state='uploaded';digest="sha256:$($hashes[$name])"}
    })
    if(@(Get-MissingAssets $remote $hashes).Count){throw 'Repeat upload'}
    if(@(Get-MissingAssets $remote[1..6] $hashes).Count -ne 1){throw 'Partial upload'}
    $digest=$remote[0].digest
    $remote[0].digest='wrong'
    Assert-Rejected {Get-MissingAssets $remote $hashes} 'Existing release file differs*'
    $remote[0].digest=$digest
    $source=[IO.File]::ReadAllText("$PSScriptRoot/../README.md")
    $new=Update-DownloadLinks $source "v$version" $hashes
    if(($new.Split("/download/v$version/").Length -ne 6) -or !$new.Contains("/tag/v$version)")){throw 'Wrong links'}
    if((Update-DownloadLinks $new "v$version" $hashes) -cne $new){throw 'Non-idempotent links'}
    Assert-Rejected {Update-DownloadLinks 'No links' "v$version" $hashes} 'Expected one README link*'
    # Shadow the CLI throughout the simulation, including all write operations.
    function gh {
        $global:LASTEXITCODE=0
        if($args[0] -eq 'release' -and $args[1] -eq 'upload'){
            if($args.Count -ne 6 -or $args[5] -ne (Join-Path $dir.FullName $remote[0].name)){throw 'Unexpected upload'}
            $mock.assets=$remote
            return
        }
        if($args[0] -ne 'api'){throw 'Unexpected command'}
        switch($args[1]){
            'repos/davallop/cassview/releases/42' {return ($mock | ConvertTo-Json -Depth 4)}
            'repos/davallop/cassview/releases/latest' {return (@{id=$latestId}|ConvertTo-Json)}
            'repos/davallop/cassview/contents/README.md?ref=main' {return ($blob|ConvertTo-Json)}
            '--silent' {
                if($args[3] -ne 'PUT' -or 'sha=abc' -notin $args -or 'branch=main' -notin $args -or
                    "content=$expectedContent" -notin $args){throw 'Wrong README request'}
                $blob.content=$expectedContent
                $blob.writes++
            }
            default {throw 'Unexpected API endpoint'}
        }
    }
    $mock=@{id=42;tag_name="v$version";assets=$remote[1..6];draft=$false;prerelease=$true}
    $old=$new.Replace("/v$version","/v0.0.0")
    $blob=@{sha='abc';content=[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($old));writes=0}
    $expectedContent=[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($new))
    $saved=$env:GITHUB_EVENT_NAME,$env:GITHUB_REPOSITORY,$env:GITHUB_EVENT_PATH
    try {
        $env:GITHUB_EVENT_NAME='push'
        $env:GITHUB_REPOSITORY='davallop/cassview'
        $env:GITHUB_EVENT_PATH=Join-Path $dir.FullName 'event.json'
        Assert-Rejected {Publish-CassView $dir.FullName} 'Requires a CassView*'
        $env:GITHUB_EVENT_NAME='release'
        Set-Content $env:GITHUB_EVENT_PATH '{"action":"published","release":{"tag_name":"wrong"}}'
        Assert-Rejected {Publish-CassView $dir.FullName} 'Tag and POM*'
        @{action='published';release=$mock}|ConvertTo-Json -Depth 5|Set-Content $env:GITHUB_EVENT_PATH
        $latestId=42
        Publish-CassView $dir.FullName
        if($mock.assets.Count -ne 7 -or $blob.writes){throw 'Unexpected prerelease result'}
        $mock.prerelease=$false
        $latestId=43
        Publish-CassView $dir.FullName
        if($blob.writes){throw 'Older release changed README'}
        $latestId=42
        Publish-CassView $dir.FullName
        Publish-CassView $dir.FullName
        if($blob.writes -ne 1){throw 'Expected exactly one README update'}
    } finally {
        $env:GITHUB_EVENT_NAME,$env:GITHUB_REPOSITORY,$env:GITHUB_EVENT_PATH=$saved
    }
    Add-Content (Join-Path $dir.FullName $formats.linux[0]) 'Invalid'
    Assert-Rejected {Get-PackageSet $dir.FullName $version} 'Invalid checksum*'
    Write-Output 'Release checks passed.'
} finally {
    $dir.Delete($true)
}
