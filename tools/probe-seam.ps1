<#
.SYNOPSIS
One-command seam probe. Everything runs at once in a single Gradle invocation:
hash capture is chained into :core:test by the captureShadowHashes and
patchShadowHashes tasks (core/build.gradle), so one invocation does
capture -> patch -> full test -> compile -> shot. The jvm-engine :engine-3d:test
run starts in parallel as a job and is collected at the end.

Defaults aim at the (6,-11)/(7,-11) terrain seam from gl=(57324,383,87055)
yaw=170.08 pitch=-16.52. Step dumps land in build/step-*.png
(step-02g-terrain-layers.png shows per-layer blend colors). The full log is
saved to build/probe-seam-shot.log, the engine log to build/probe-engine.log.

.EXAMPLE
.\tools\probe-seam.ps1
.EXAMPLE
.\tools\probe-seam.ps1 -SkipShot
.EXAMPLE
.\tools\probe-seam.ps1 -X 50982 -Y -86318 -Z 273 -Yaw 88.21 -Pitch 1.08 -WaitSec 12
#>
param(
    [long]$X = 57324,
    [long]$Y = -87055,
    [long]$Z = 286,
    [double]$Yaw = 170.08,
    [double]$Pitch = -16.52,
    [int]$WaitSec = 12,
    [switch]$SkipHashCapture,
    [switch]$SkipEngineTests,
    [switch]$SkipBuild,
    [switch]$SkipShot
)

# Continue, not Stop: Gradle writes WARNING lines to stderr, and Stop turns
# 2>&1 native output into a NativeCommandError. Exit codes are checked instead.
$ErrorActionPreference = 'Continue'
$root = Split-Path $PSScriptRoot -Parent
Set-Location $root
$stamp = Get-Date

function Invoke-GradleMw {
    param([string[]]$GradleArgs)
    Write-Host "[mw] gradlew.bat $($GradleArgs -join ' ')"
    $out = & .\gradlew.bat @GradleArgs 2>&1 | Out-String
    $code = $LASTEXITCODE
    $buildLine = ($out -split "`r?`n" | Select-String -Pattern "BUILD (SUCCESSFUL|FAILED)" | Select-Object -Last 1).Line
    Write-Host "[mw] exit=$code $buildLine"
    return @($code, $out)
}

# Engine tests run alongside, in parallel.
$engineJob = $null
$engineCode = 0
if (-not $SkipEngineTests -and -not $SkipBuild) {
    $engineDir = Join-Path (Split-Path $root -Parent) "jvm-engine"
    $engineLog = Join-Path $root "build\probe-engine.log"
    New-Item -ItemType Directory -Force -Path (Split-Path $engineLog) | Out-Null
    Write-Host "[engine] starting :engine-3d:test in parallel (log: build/probe-engine.log)"
    $engineJob = Start-Job -ScriptBlock {
        param($dir, $log)
        $ErrorActionPreference = 'Continue'
        Set-Location $dir
        $o = & .\gradlew.bat :engine-3d:test 2>&1 | Out-String
        [System.IO.File]::WriteAllText($log, $o, (New-Object System.Text.UTF8Encoding($false)))
        $LASTEXITCODE
    } -ArgumentList $engineDir, $engineLog
}

$gradleArgs = @()
if (-not $SkipBuild) {
    $gradleArgs += @(":core:test", ":lwjgl3:compileJava")
    if (-not $SkipHashCapture) {
        $gradleArgs += "-PrebaselineHashes=$(Join-Path $root 'build\shadow-hashes.txt')"
    }
}
$shotLog = Join-Path $root "build\probe-seam-shot.log"
if (-not $SkipShot) {
    Get-ChildItem (Join-Path $root "build\step-*.png") -ErrorAction SilentlyContinue | Remove-Item -Force
    $inv = [Globalization.CultureInfo]::InvariantCulture
    $shotArgs = "shot {0} {1} {2} {3} {4} {5}" -f $X, $Y, $Z,
        $Yaw.ToString("0.##", $inv), $Pitch.ToString("0.##", $inv), $WaitSec
    $gradleArgs += @(":lwjgl3:run", "--args=$shotArgs")
}
if ($gradleArgs.Count -eq 0) { throw "Nothing to do: build and shot both skipped." }

$old = @{}
foreach ($n in "JVMMW_DEBUG_DUMPSTEPS", "JVMMW_DEBUG_NOCULL", "PARTICLES_DEBUG") {
    $old[$n] = [Environment]::GetEnvironmentVariable($n)
}
$env:JVMMW_DEBUG_DUMPSTEPS = "1"
$env:JVMMW_DEBUG_NOCULL = "0"
$env:PARTICLES_DEBUG = "0"
try {
    $mwCode, $mwOut = Invoke-GradleMw $gradleArgs
} finally {
    foreach ($n in $old.Keys) { [Environment]::SetEnvironmentVariable($n, $old[$n]) }
}

if ($engineJob) {
    $engineCode = Receive-Job $engineJob -Wait | Select-Object -Last 1
    Write-Host "[engine] exit=$engineCode"
    if ($engineCode -ne 0) {
        Get-Content (Join-Path $root "build\probe-engine.log") -Tail 30
    }
}

$mwOut -split "`r?`n" |
    Select-String -Pattern "patchShadowHashes|glError=|fps=" |
    ForEach-Object { Write-Host $_.Line }

if (-not $SkipShot) {
    [System.IO.File]::WriteAllText($shotLog, $mwOut, (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "[shot] full log: build/probe-seam-shot.log"
    $steps = @(Get-ChildItem (Join-Path $root "build\step-*.png") -ErrorAction SilentlyContinue | Sort-Object Name)
    Write-Host "[shot] fresh step PNGs ($($steps.Count)):"
    $steps | ForEach-Object { Write-Host "  build/$($_.Name)  $($_.Length) bytes  $($_.LastWriteTime.ToString('HH:mm:ss'))" }
}

Write-Host "=== probe-seam done in $([int]((Get-Date) - $stamp).TotalSeconds)s (mw exit=$mwCode, engine exit=$engineCode) ==="
if ($mwCode -ne 0 -or $engineCode -ne 0) {
    Write-Host "FAILED. Tail of mw output:"
    Write-Host (($mwOut -split "`r?`n" | Select-Object -Last 40) -join "`n")
    exit 1
}
if (-not $SkipShot) {
    $steps = @(Get-ChildItem (Join-Path $root "build\step-*.png") -ErrorAction SilentlyContinue)
    if ($steps.Count -eq 0) { Write-Host "No step PNGs written - check build/probe-seam-shot.log"; exit 1 }
}
