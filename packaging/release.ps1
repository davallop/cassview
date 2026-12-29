# Publish files only for an existing GitHub release. Dot-source for offline checks.
param([string]$Directory='packages',[ValidateSet('Windows','Linux')][string]$Platform,
      [switch]$Finalize,[string]$PrivateTag)
$ErrorActionPreference='Stop'

function Get-PackageNames([string]$Version) {
    if($Version -notmatch '^\d+\.\d+\.\d+$'){throw 'Expected a numeric Maven version.'}
    return [ordered]@{
        windows=@("CassView-$Version.msi","CassView-$Version-windows-x64.zip")
        linux=@("cassview_${Version}_amd64.deb","cassview-$Version-1.x86_64.rpm","CassView-$Version-x86_64.AppImage")
    }
}

function Merge-PackageChecks([string]$Version,[string]$Windows,[string]$Linux) {
    $groups=Get-PackageNames $Version
    $all=[ordered]@{}
    foreach($os in $groups.Keys){
        $json=if($os -eq 'windows'){$Windows}else{$Linux}
        if(!$json){throw "Missing checks for $os"}
        $entries=ConvertFrom-Json -InputObject $json -AsHashtable
        $expected=$groups[$os]+@("SHA256SUMS-$os")
        if($entries -isnot [System.Collections.IDictionary] -or $entries.Count -ne $expected.Count){
            throw "Unexpected package count for $os"
        }
        foreach($file in $expected){
            if($file -cnotin $entries.Keys -or $entries[$file] -isnot [string] -or $entries[$file] -cnotmatch '^[a-f0-9]{64}$'){
                throw "Invalid digest for $file"
            }
            $all[$file]=$entries[$file]
        }
    }
    return $all
}

function Get-PackageSet([string]$Path,[string]$Version,
        [ValidateSet('windows','linux')][string[]]$Platforms=@('windows','linux')) {
    $groups=Get-PackageNames $Version
    $hashes=[ordered]@{}
    foreach($platform in $Platforms){
        $platform=$platform.ToLowerInvariant()
        $manifest="SHA256SUMS-$platform"
        $file=Join-Path $Path $manifest
        $expected=$groups[$platform]
        foreach($line in Get-Content -LiteralPath $file){
            if($line -cnotmatch '^([0-9a-f]{64})  (?:\./)?([^/\\]+)$'){throw "Invalid entry in $manifest"}
            $name=$Matches[2]
            if($name -cnotin $expected -or $hashes.Contains($name)){throw "Unexpected file in $manifest"}
            $payload=Get-Item -LiteralPath (Join-Path $Path $name)
            if(!$payload.Length -or (Get-FileHash -LiteralPath $payload.FullName).Hash -ne $Matches[1]){
                throw "Invalid checksum for $name"
            }
            $hashes[$name]=$Matches[1]
        }
        foreach($name in $expected){if(!$hashes.Contains($name)){throw "Missing $name"}}
        $hashes[$manifest]=(Get-FileHash -LiteralPath $file).Hash.ToLowerInvariant()
    }
    return $hashes
}

function Get-MissingAssets($Assets,$Hashes) {
    foreach($name in $Hashes.Keys){
        $remote=@($Assets | Where-Object name -CEQ $name)
        if(!$remote.Count){$name;continue}
        if($remote.Count -ne 1 -or $remote[0].state -ne 'uploaded' -or
                $remote[0].digest -ne "sha256:$($Hashes[$name])"){
            throw "Existing release file differs: $name. Refusing to overwrite."
        }
    }
}

function Update-DownloadLinks([string]$Text,[string]$Tag,$Hashes) {
    $base='https://github.com/davallop/cassview/releases'
    foreach($name in $Hashes.Keys){
        if($name.StartsWith('SHA256SUMS-')){continue}
        $ext=[regex]::Escape([IO.Path]::GetExtension($name))
        $pattern=[regex]::Escape($base)+'/download/v[0-9.]+/[^/)\s]+'+$ext+'(?=\))'
        if([regex]::Matches($Text,$pattern).Count -ne 1){throw "Expected one README link for $ext"}
        $Text=[regex]::Replace($Text,$pattern,"$base/download/$Tag/$name")
    }
    $pattern=[regex]::Escape($base)+'/tag/v[0-9.]+(?=\))'
    if([regex]::Matches($Text,$pattern).Count -ne 1){throw 'Expected one release link.'}
    return [regex]::Replace($Text,$pattern,"$base/tag/$Tag")
}

function Read-GitHubJson([string]$Endpoint) {
    $json=gh api $Endpoint
    if($LASTEXITCODE){throw "GitHub request failed for $Endpoint"}
    return $json | ConvertFrom-Json
}

function Publish-CassView([string]$Path,[string]$Target,[switch]$Finalize,[string]$PrivateTag) {
    $version=([xml](Get-Content "$PSScriptRoot/../pom.xml" -Raw)).project.version
    $tag="v$version"
    $api='repos/davallop/cassview'
    if($PrivateTag){
        if($env:GITHUB_ACTIONS -or $Target -or $Finalize){throw 'Private upload requires a local full build.'}
        if($PrivateTag -cne $tag){throw 'Tag and POM must match.'}
        if((Read-GitHubJson $api).private -ne $true){throw 'Private repository required.'}
        $id=(Read-GitHubJson "$api/releases/tags/$tag").id
    }else{
        if($env:GITHUB_EVENT_NAME -ne 'release' -or $env:GITHUB_REPOSITORY -cne 'davallop/cassview'){
            throw 'Requires a CassView release event.'
        }
        $event=Get-Content $env:GITHUB_EVENT_PATH -Raw | ConvertFrom-Json
        if($event.action -ne 'published' -or $event.release.tag_name -cne $tag){throw 'Tag and POM must match.'}
        $id=$event.release.id
    }
    if(!$id){throw 'Missing release ID.'}
    if($Finalize){
        $hashes=Merge-PackageChecks $version $env:WINDOWS_CHECKS $env:LINUX_CHECKS
    } elseif($Target){
        $hashes=Get-PackageSet $Path $version -Platforms $Target
    } else {
        $hashes=Get-PackageSet $Path $version
    }
    $endpoint="$api/releases/$id"
    $release=Read-GitHubJson $endpoint
    if($release.tag_name -cne $tag -or $release.draft){throw 'Release changed.'}
    $missing=@(Get-MissingAssets $release.assets $hashes)
    if($Finalize -and $missing.Count){throw 'Incomplete release.'}
    if($missing.Count){
        $files=@($missing|ForEach-Object {Join-Path $Path $_})
        gh release upload $tag --repo davallop/cassview @files
        if($LASTEXITCODE){throw 'Release upload failed.'}
    }
    $release=Read-GitHubJson $endpoint
    if(@(Get-MissingAssets $release.assets $hashes).Count){throw 'Incomplete release.'}
    if($release.draft -or $release.tag_name -cne $tag){throw 'Release changed.'}
    if($PrivateTag -or $Target -or $release.prerelease){return}
    if((Read-GitHubJson "$api/releases/latest").id -ne $release.id){return}
    # Update only the download URLs, using the current main blob SHA as a concurrency guard.
    $readme=Read-GitHubJson "$api/contents/README.md?ref=main"
    $before=[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($readme.content))
    $after=Update-DownloadLinks $before $tag $hashes
    if($after -ceq $before){return}
    $encoded=[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($after))
    gh api --silent --method PUT "$api/contents/README.md" -f branch=main -f "sha=$($readme.sha)" -f "content=$encoded" -f "message=Update CassView downloads to $tag"
    if($LASTEXITCODE){throw 'README update failed. Check branch rules or concurrent edits.'}
}

if($MyInvocation.InvocationName -ne '.'){Publish-CassView $Directory $Platform -Finalize:$Finalize -PrivateTag $PrivateTag}
