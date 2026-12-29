param([Parameter(Mandatory)][string]$Previous,[string]$Current)
$ErrorActionPreference='Stop'
if(!$Current){
    $version=([xml](Get-Content "$PSScriptRoot/../pom.xml" -Raw)).project.version
    $Current="$PSScriptRoot/../target/v$version/app"
}
$temp=[IO.Directory]::CreateTempSubdirectory('cassview-upgrade-')
try {
    $separator=[IO.Path]::PathSeparator
    foreach($path in $Previous,$Current){
        $app=(Resolve-Path -LiteralPath $path).Path
        $cp="$app/cassview.jar$separator$app/lib/*"
        $mode=if(Test-Path "$temp/fixture"){'check'}else{'seed'}
        & javac -encoding UTF-8 -cp $cp -d $temp.FullName "$PSScriptRoot/WorkspaceCheck.java"
        if($LASTEXITCODE){throw 'Cannot compile workspace check.'}
        & java "-Duser.home=$temp" -cp "$temp$separator$cp" app.cassview.WorkspaceCheck $mode $temp.FullName
        if($LASTEXITCODE){throw "Workspace check failed for $app"}
    }
} finally {
    $temp.Delete($true)
}
