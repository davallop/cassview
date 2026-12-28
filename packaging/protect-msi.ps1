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
    # JDK 21 can omit LaunchCondition. Schedule an MSI error after related products are found.
    Invoke-MsiSql 'INSERT INTO CustomAction (Action, `Type`, Target) VALUES (''CassViewBlockDowngrade'', 19, ''A newer version of CassView is already installed.'')'
    foreach($table in 'InstallUISequence','InstallExecuteSequence'){
        $view=$db.OpenView("SELECT Sequence FROM $table WHERE Action='JpFindRelatedProducts'")
        $view.Execute()
        $step=$view.Fetch()
        if(!$step){throw "Missing related product check in $table"}
        $seq=$step.IntegerData(1)+1
        $view.Close()
        Invoke-MsiSql "INSERT INTO $table (Action, ``Condition``, Sequence) VALUES ('CassViewBlockDowngrade', 'NOT Installed AND JP_DOWNGRADABLE_FOUND', $seq)"
    }
    $db.Commit()
} finally {
    [void][Runtime.InteropServices.Marshal]::FinalReleaseComObject($db)
}
