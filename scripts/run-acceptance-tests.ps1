[CmdletBinding()]
param(
    [switch]$AcceptanceOnly
)

$ErrorActionPreference = 'Stop'
$script:isWindowsHost = ([Environment]::OSVersion.Platform -eq [PlatformID]::Win32NT)
$script:isLinuxHost = (!$script:isWindowsHost -and [bool](Get-Command apt-get -ErrorAction SilentlyContinue))
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$reportBase = Join-Path $repoRoot '.opsdesk-test-results'
$runId = 'run-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + ([Guid]::NewGuid().ToString('N').Substring(0, 8))
$reportDir = Join-Path $reportBase $runId
$logsDir = Join-Path $reportDir 'logs'
$composeFile = Join-Path $repoRoot 'docker-compose.acceptance.yml'
$project = ('opsdesk-acceptance-' + [Guid]::NewGuid().ToString('N').Substring(0, 12)).ToLowerInvariant()
$stageResults = [System.Collections.Generic.List[object]]::new()
$script:acceptanceStackMayExist = $false
$script:isolationValidated = $false
$script:composeProject = $project
$script:composeFilePath = $composeFile
$script:reportPath = $reportDir
$script:secretValues = [System.Collections.Generic.List[string]]::new()
$script:runStarted = [DateTimeOffset]::UtcNow

New-Item -ItemType Directory -Path $logsDir -Force | Out-Null

function Protect-Text([string]$Text) {
    $safe = $Text
    foreach ($secret in $script:secretValues) {
        if ($secret) { $safe = $safe.Replace($secret, '[REDACTED]') }
    }
    $safe = [regex]::Replace($safe, '(?i)(password|token|secret|authorization)(\s*[=:]\s*)[^,\s]+', '$1$2[REDACTED]')
    return $safe
}

function Invoke-Checked {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [Parameter(Mandatory = $true)][string]$File,
        [Parameter(Mandatory = $true)][string[]]$Arguments,
        [string]$WorkingDirectory = $repoRoot
    )

    $rawLog = Join-Path $logsDir ($Name + '.raw.log')
    $safeLog = Join-Path $logsDir ($Name + '.log')
    $previousErrorActionPreference = $ErrorActionPreference
    $nativePreference = Get-Variable -Name 'PSNativeCommandUseErrorActionPreference' -ErrorAction SilentlyContinue
    $previousNativePreference = $null
    if ($null -ne $nativePreference) {
        $previousNativePreference = $nativePreference.Value
    }

    $code = $null
    $invocationFailure = $null
    Push-Location $WorkingDirectory
    try {
        # External programs can write warnings/progress to stderr on success.
        # Capture all streams, then judge the stage using the native exit code.
        $ErrorActionPreference = 'Continue'
        if ($null -ne $nativePreference) {
            Set-Variable -Name 'PSNativeCommandUseErrorActionPreference' -Value $false
        }

        try {
            & $File @Arguments *> $rawLog
            $code = $LASTEXITCODE
        }
        catch {
            $invocationFailure = [string]$_.Exception.Message
        }
    }
    finally {
        if ($null -ne $nativePreference) {
            Set-Variable -Name 'PSNativeCommandUseErrorActionPreference' -Value $previousNativePreference
        }
        $ErrorActionPreference = $previousErrorActionPreference
        Pop-Location
    }

    $rawText = ''
    if (Test-Path -LiteralPath $rawLog) {
        $rawText = Get-Content -LiteralPath $rawLog -Raw -ErrorAction SilentlyContinue
    }
    Set-Content -LiteralPath $safeLog -Value (Protect-Text ([string]$rawText)) -Encoding utf8
    Remove-Item -LiteralPath $rawLog -Force -ErrorAction SilentlyContinue

    if ($invocationFailure) {
        throw ("{0} could not be started: {1}. See {2}." -f $Name, $invocationFailure, $safeLog)
    }
    if ($null -eq $code) {
        throw ("{0} did not produce a native process exit code. See {1}." -f $Name, $safeLog)
    }
    if ($code -ne 0) {
        $tail = (Get-Content -LiteralPath $safeLog -Tail 30 -ErrorAction SilentlyContinue) -join [Environment]::NewLine
        throw ("{0} exited with code {1}. {2}" -f $Name, $code, $tail)
    }