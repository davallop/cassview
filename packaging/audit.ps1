# Run after mvn package. Inputs are public Maven coordinates only.
param([string]$Repo="$HOME/.m2/repository",[string]$App,[switch]$Scan)
$ErrorActionPreference="Stop"
function Get-DeclaredTerms($Project,[string]$Repository) {
    # Resolve inherited declarations using only the already downloaded parent POMs.
    for($depth=0;$depth -lt 12;$depth++){
        if($Project.licenses.license){
            return (($Project.licenses.license | ForEach-Object {$_.name}) -join ' / ')
        }
        $parent=$Project.parent
        if(!$parent){break}
        $group=$parent.groupId.Replace('.','/')
        $id=$parent.artifactId
        $v=$parent.version
        $path=Join-Path $Repository "$group/$id/$v/$id-$v.pom"
        $Project=([xml](Get-Content -LiteralPath $path -Raw)).project
    }
    throw 'Missing Maven license declaration.'
}
if(!$App){
    $release=([xml](Get-Content "$PSScriptRoot/../pom.xml" -Raw)).project.version
    $App="$PSScriptRoot/../target/v$release/app"
}
$inventory=Import-Csv "$PSScriptRoot/../docs/dependencies.csv"
$libs=Get-ChildItem "$App/lib" -Filter *.jar
if(!$libs -or $inventory.Count -ne $libs.Count){throw 'Update the dependency inventory.'}
$queries=foreach($lib in $libs){
    $entry=@($inventory|Where-Object File -eq $lib.Name)
    if($entry.Count -ne 1 -or $entry[0].SHA256 -ne (Get-FileHash $lib.FullName).Hash){throw "Unreviewed library $lib"}
    $name=$lib.BaseName -replace '-native$',''
    $pom=@(Get-ChildItem -LiteralPath $Repo -File -Recurse -Filter "$name.pom")
    if($pom.Count -ne 1){throw "Cannot resolve POM for $name"}
    $project=([xml][IO.File]::ReadAllText($pom[0].FullName)).project
    if((Get-DeclaredTerms $project $Repo) -cne $entry[0].DeclaredLicense){
        throw "Review license declaration for $name"
    }
    $group=if($project.groupId){$project.groupId}else{$project.parent.groupId}
    $version=$pom[0].Directory.Name
    @{package=@{name="$group`:$($project.artifactId)";ecosystem="Maven"};version=$version}
}
Write-Output "Verified $($queries.Count) libraries"
if($Scan){
    $payload=@{queries=$queries}|ConvertTo-Json -Depth 6
    $result=Invoke-RestMethod -Uri 'https://api.osv.dev/v1/querybatch' -Method Post -ContentType 'application/json' -Body $payload -TimeoutSec 60
    if($result.results.Count -ne $queries.Count){throw 'Incomplete OSV response'}
    $alerts=0
    for($i=0;$i -lt $queries.Count;$i++){
        $item=$result.results[$i]
        if($item.next_page_token){throw 'Incomplete advisory list'}
        foreach($advisory in $item.vulns){
            $alerts++
            "$($queries[$i].package.name) $($queries[$i].version) $($advisory.id)"
        }
    }
    if($alerts){throw "$alerts advisory matches require review."}
    'No advisory matches reported by OSV for the supplied versions.'
}
