# Synthetic related products carry one registry marker and no application files.
$ErrorActionPreference='Stop'
if($env:LAB_RUNNER -ne 'github-hosted' -or $env:GITHUB_ACTIONS -ne 'true'){
    throw 'Only run on a disposable GitHub-hosted Windows runner.'
}
$package=(Get-Item "$env:DIST/*.msi").FullName
$lab=Join-Path $env:RUNNER_TEMP 'cassview-upgrade'
New-Item $lab -ItemType Directory | Out-Null
$marker='HKCU:\Software\CassViewUpgradeTest'
function New-TestProduct([string]$Version) {
    $base=Join-Path $lab $Version
    @"
<Wix xmlns="http://schemas.microsoft.com/wix/2006/wi">
  <Product Id="*" Name="CassView test $Version" Language="1033" Version="$Version"
           Manufacturer="CassView" UpgradeCode="4C049EF5-0999-3707-A463-A7F8CE8DB3E2">
    <Package InstallerVersion="500" Compressed="yes" InstallScope="perUser"/>
    <Media Id="1"/>
    <Directory Id="TARGETDIR" Name="SourceDir">
      <Component Id="Marker" Guid="*">
        <RegistryValue Root="HKCU" Key="Software\CassViewUpgradeTest" Name="Version"
                       Type="string" Value="$Version" KeyPath="yes"/>
      </Component>
    </Directory>
    <Feature Id="Test" Level="1"><ComponentRef Id="Marker"/></Feature>
  </Product>
</Wix>
"@ | Set-Content "$base.wxs"
    & candle.exe -nologo -out "$base.wixobj" "$base.wxs"
    if($LASTEXITCODE){throw 'Cannot compile MSI fixture.'}
    & light.exe -nologo -out "$base.msi" "$base.wixobj"
    if($LASTEXITCODE){throw 'Cannot link MSI fixture.'}
}
function Invoke-InstallerTest($Mode,$File,$Name,$Expected=0) {
    $File=(Resolve-Path -LiteralPath $File).ProviderPath
    $log=Join-Path $lab "$Name.log"
    $result=Start-Process msiexec.exe -ArgumentList "$Mode `"$File`" /qn /norestart /L*v `"$log`"" -WindowStyle Hidden -Wait -PassThru
    if($result.ExitCode -ne $Expected){
        Get-Content $log | Select-String 'Return value 3|MainEngineThread|Error [0-9]+' -Context 4,0 | Select-Object -Last 3
        throw "$Name failed with exit code $($result.ExitCode)"
    }
}
New-TestProduct '0.0.1'
New-TestProduct '254.0.0'
Invoke-InstallerTest /i "$lab/0.0.1.msi" older
if((Get-ItemPropertyValue $marker Version) -ne '0.0.1'){throw 'Missing older product.'}
Invoke-InstallerTest /i $package upgrade
if(Get-ItemProperty $marker -Name Version -ErrorAction SilentlyContinue){throw 'Older product still installed.'}
Invoke-InstallerTest /x $package uninstall
Invoke-InstallerTest /i "$lab/254.0.0.msi" newer
Invoke-InstallerTest /i $package downgrade 1603
if(!(Select-String -Path "$lab/downgrade.log" -SimpleMatch 'A newer version of CassView is already installed.')){
    throw 'Expected an explicit downgrade rejection.'
}
if((Get-ItemPropertyValue $marker Version) -ne '254.0.0'){throw 'Newer product removed.'}
Invoke-InstallerTest /x "$lab/254.0.0.msi" cleanup
