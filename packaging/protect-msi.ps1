# Apply the downgrade guard before signing or computing release checksums.
param([Parameter(Mandatory)][string]$Path)
$ErrorActionPreference='Stop'
$installer=New-Object -ComObject WindowsInstaller.Installer
$db=$installer.OpenDatabase((Resolve-Path -LiteralPath $Path).Path,1)
function Invoke-MsiSql([string]$Sql) {
    $view=$db.OpenView($Sql)
    try { $view.Execute() } finally { $view.Close() }
}
try {
    $view=$db.OpenView("SELECT * FROM Upgrade WHERE ActionProperty='JP_DOWNGRADABLE_FOUND'")
    $view.Execute()
    $row=$view.Fetch()
    if(!$row -or !$row.StringData(2) -or $row.StringData(3)){throw 'Unexpected jpackage upgrade table.'}
    # msidbUpgradeAttributesOnlyDetect keeps newer products out of RemoveExistingProducts.
    $row.IntegerData(5)=$row.IntegerData(5) -bor 2
    $view.Modify(4,$row)
    if($view.Fetch()){throw 'Multiple downgrade rules found.'}
    $view.Close()
    Invoke-MsiSql 'INSERT INTO LaunchCondition (`Condition`, Description) VALUES (''Installed OR NOT JP_DOWNGRADABLE_FOUND'', ''A newer version of CassView is already installed.'')'
    $db.Commit()
} finally {
    [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($db)
}
