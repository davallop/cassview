param([string]$OutputDirectory)
$ErrorActionPreference='Stop'
$version=([xml](Get-Content pom.xml -Raw)).project.version
$base="target/v$version"
$dist=if($OutputDirectory){[IO.Path]::GetFullPath($OutputDirectory,$PWD.Path)}else{"$base/dist"}
$env:Path="$env:JAVA_HOME/bin;$env:Path"
function Invoke-Checked([string]$tool,[string[]]$arguments) {
    & $tool @arguments
    if($LASTEXITCODE){throw "$tool failed with code $LASTEXITCODE"}
}
Invoke-Checked java @('packaging/Notices.java',"$base/app")
Invoke-Checked jpackage @('--type','app-image','--input',"$base/app",'--dest',$dist,'--name','CassView','--main-jar','cassview.jar','--app-version',$version,'--add-modules','ALL-MODULE-PATH','--icon','packaging/CassView.ico','--vendor','Daniel Valdés López')
Invoke-Checked java @('packaging/Notices.java',"$dist/CassView/app",'--verify')
if(!(Get-Item "$dist/CassView/runtime/legal/java.base/LICENSE").Length){throw 'Missing Java runtime license'}
Invoke-Checked jpackage @('--type','msi','--win-upgrade-uuid','4C049EF5-0999-3707-A463-A7F8CE8DB3E2','--app-image',"$dist/CassView",'--dest',$dist,'--name','CassView','--app-version',$version,'--win-menu','--win-shortcut','--win-per-user-install','--icon','packaging/CassView.ico','--vendor','Daniel Valdés López')
Invoke-Checked pwsh @('-NoProfile','-File',"$PSScriptRoot/protect-msi.ps1",'-Path',"$dist/CassView-$version.msi")
[IO.Compression.ZipFile]::CreateFromDirectory((Resolve-Path "$dist/CassView").Path,(Join-Path (Resolve-Path $dist).Path "CassView-$version-windows-x64.zip"),[IO.Compression.CompressionLevel]::Optimal,$true)
Get-ChildItem "$dist/*.msi","$dist/*.zip"|ForEach-Object {"$((Get-FileHash $_.FullName).Hash.ToLowerInvariant())  $($_.Name)"}|Set-Content "$dist/SHA256SUMS-windows" -Encoding ascii
