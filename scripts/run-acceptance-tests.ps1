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

function Invoke-Checked([string]$Name, [string]$File, [string[]]$Arguments, [string]$WorkingDirectory = $repoRoot) {
    $rawLog = Join-Path $logsDir ($Name + '.raw.log')
    $safeLog = Join-Path $logsDir ($Name + '.log')
    $nativePreference = Get-Variable -Name PSNativeCommandUseErrorActionPreference -ErrorAction SilentlyContinue
    $previousNativePreference = if ($nativePreference) { $nativePreference.Value } else { $null }
    $previousErrorActionPreference = $ErrorActionPreference
    $code = $null
    try {
        Push-Location $WorkingDirectory
        try {
            $ErrorActionPreference = 'Continue'
            if ($nativePreference) { $PSNativeCommandUseErrorActionPreference = $false }
            & $File @Arguments *> $rawLog
            $code = $LASTEXITCODE
        } finally {
            Pop-Location
        }
    }
    finally {
        $ErrorActionPreference = $previousErrorActionPreference
        if ($nativePreference) { $PSNativeCommandUseErrorActionPreference = $previousNativePreference }
        $rawText = if (Test-Path -LiteralPath $rawLog) { Get-Content -LiteralPath $rawLog -Raw -ErrorAction SilentlyContinue } else { '' }
        Set-Content -LiteralPath $safeLog -Value (Protect-Text ([string]$rawText)) -Encoding utf8
        Remove-Item -LiteralPath $rawLog -Force -ErrorAction SilentlyContinue
    }
    if ($null -eq $code) { throw "$Name did not produce a native process exit code. See $safeLog." }
    if ($code -ne 0) {
        $tail = (Get-Content $safeLog -Tail 30 -ErrorAction SilentlyContinue) -join [Environment]::NewLine
        throw "$Name exited with code $code. $tail"
    }
}

function Invoke-Stage([string]$Name, [scriptblock]$Action) {
    $started = [DateTimeOffset]::UtcNow
    Write-Host "== $Name =="
    try {
        & $Action
        $stageResults.Add([pscustomobject]@{
            name = $Name; status = 'PASS'; durationSeconds = [math]::Round(([DateTimeOffset]::UtcNow - $started).TotalSeconds, 2); reason = $null
        })
        Write-Host ("PASS {0} ({1:N1}s)" -f $Name, ([DateTimeOffset]::UtcNow - $started).TotalSeconds)
    }
    catch {
        $safeReason = Protect-Text $_.Exception.Message
        $stageResults.Add([pscustomobject]@{
            name = $Name; status = 'FAIL'; durationSeconds = [math]::Round(([DateTimeOffset]::UtcNow - $started).TotalSeconds, 2); reason = $safeReason
        })
        Write-Host ("FAIL {0}: {1}" -f $Name, $safeReason) -ForegroundColor Red
    }
}

function Get-FreeLocalPort {
    $listener = [System.Net.Sockets.TcpListener]::new([System.Net.IPAddress]::Loopback, 0)
    try { $listener.Start(); return ([System.Net.IPEndPoint]$listener.LocalEndpoint).Port }
    finally { $listener.Stop() }
}

function New-RandomSecret {
    $bytes = [byte[]][System.Array]::CreateInstance([byte], 32)
    $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($bytes) }
    finally { $generator.Dispose() }
    return ([System.BitConverter]::ToString($bytes).Replace('-', '') + 'aA9!')
}

function Get-ComposeArgs([string[]]$Extra) {
    return @('compose', '--project-name', $script:composeProject, '--file', $script:composeFilePath) + $Extra
}

function Assert-ComposeIsolation($Config, [string]$ProjectName) {
    $volumeNames = @($Config.volumes.PSObject.Properties | ForEach-Object { [string]$_.Value.name })
    if ($volumeNames.Count -ne 1 -or !$volumeNames[0].StartsWith("$ProjectName-", [StringComparison]::OrdinalIgnoreCase)) { throw 'Safety check failed: acceptance storage is not uniquely scoped to this test run.' }
    $serviceNames = @($Config.services.PSObject.Properties.Name | Sort-Object)
    if (Compare-Object @('backend', 'frontend', 'postgres') $serviceNames) { throw 'Safety check failed: unexpected service set in acceptance Compose.' }
    if (@($Config.networks.PSObject.Properties | Where-Object { $_.Value.external }).Count -gt 0) { throw 'Safety check failed: external networks are forbidden.' }
    foreach ($service in $Config.services.PSObject.Properties) {
        if ($service.Value.container_name) { throw 'Safety check failed: fixed container names are forbidden.' }
        $mounts = $service.Value.volumes
        if ($null -ne $mounts) {
            foreach ($mount in $mounts) {
                if ($mount.type -ne 'volume' -or $mount.source -ne 'acceptance-data' -or $service.Name -ne 'postgres') { throw 'Safety check failed: unexpected persistent storage or bind mount.' }
            }
        }
    }
    if (@($Config.services.postgres.volumes).Count -ne 1 -or $Config.services.backend.volumes -or $Config.services.frontend.volumes) { throw 'Safety check failed: only PostgreSQL may mount the acceptance volume.' }
    if (($Config | ConvertTo-Json -Depth 20) -match 'opsdesk-postgres-data|postgres-data') { throw 'Safety check failed: development storage reference found.' }
}

function Read-XmlTestCounts {
    $passed = 0; $failed = 0; $skipped = 0
    if ($AcceptanceOnly) { return @{ passed = 0; failed = 0; skipped = 0 } }
    $paths = @(
        (Join-Path $repoRoot 'backend/target/surefire-reports/TEST-*.xml'),
        (Join-Path $repoRoot 'backend/target/failsafe-reports/TEST-*.xml')
    )
    foreach ($pattern in $paths) {
        foreach ($file in (Get-ChildItem -Path $pattern -File -ErrorAction SilentlyContinue)) {
            try {
                [xml]$xml = Get-Content -Raw $file.FullName
                foreach ($case in $xml.testsuite.testcase) {
                    if ($case.skipped) { $skipped++ }
                    elseif ($case.failure -or $case.error) { $failed++ }
                    else { $passed++ }
                }
            } catch { }
        }
    }
    return @{ passed = $passed; failed = $failed; skipped = $skipped }
}

function Read-VitestCounts {
    $file = Join-Path $reportDir 'vitest-results.json'
    if (!(Test-Path $file)) { return @{ passed = 0; failed = 0; skipped = 0 } }
    try {
        $json = Get-Content -Raw $file | ConvertFrom-Json
        $cases = @($json.testResults | ForEach-Object { $_.assertionResults })
        $passed = @($cases | Where-Object { $_.status -eq 'passed' }).Count
        $failed = @($cases | Where-Object { $_.status -eq 'failed' }).Count
        $skipped = @($cases | Where-Object { $_.status -in @('pending', 'skipped', 'todo') }).Count
        return @{ passed = $passed; failed = $failed; skipped = $skipped }
    } catch { return @{ passed = 0; failed = 1; skipped = 0 } }
}

function Get-PlaywrightSpecs($Suites) {
    foreach ($suite in $Suites) {
        foreach ($spec in @($suite.specs)) { if ($null -ne $spec) { $spec } }
        if ($suite.suites) { Get-PlaywrightSpecs $suite.suites }
    }
}

function Read-PlaywrightCounts {
    $file = Join-Path $reportDir 'playwright-results.json'
    if (!(Test-Path $file)) { return @{ counts = @{ passed = 0; failed = 0; skipped = 0 }; specs = @(); available = $false } }
    try {
        $json = Get-Content -Raw $file | ConvertFrom-Json
        $specs = @(Get-PlaywrightSpecs $json.suites)
        $passed = 0; $failed = 0; $skipped = 0
        foreach ($spec in $specs) {
            $tests = @($spec.tests)
            if (!$tests -or @($tests | Where-Object { $_.status -eq 'skipped' }).Count -eq $tests.Count) { $skipped++; continue }
            if (@($tests | Where-Object { $_.status -in @('unexpected', 'timedOut', 'interrupted') }).Count -gt 0) { $failed++ }
            else { $passed++ }
        }
        return @{ counts = @{ passed = $passed; failed = $failed; skipped = $skipped }; specs = $specs; available = $true }
    } catch { return @{ counts = @{ passed = 0; failed = 1; skipped = 0 }; specs = @(); available = $true } }
}

function Write-RunReport {
    $backendCounts = Read-XmlTestCounts
    $unitCounts = Read-VitestCounts
    $browser = Read-PlaywrightCounts
    $browserCounts = $browser.counts
    $counts = @{
        passed = $backendCounts.passed + $unitCounts.passed + $browserCounts.passed
        failed = $backendCounts.failed + $unitCounts.failed + $browserCounts.failed
        skipped = $backendCounts.skipped + $unitCounts.skipped + $browserCounts.skipped
    }
    $duration = [math]::Round(([DateTimeOffset]::UtcNow - $script:runStarted).TotalSeconds, 2)

    if (!$AcceptanceOnly) {
        foreach ($kind in @('surefire', 'failsafe')) {
            $source = Join-Path $repoRoot "backend/target/$kind-reports"
            if (Test-Path $source) {
                Copy-Item -LiteralPath $source -Destination (Join-Path $reportDir "backend-$kind-reports") -Recurse -Force
            }
        }
    }

    $browserByFile = @{}
    foreach ($spec in $browser.specs) {
        $leaf = [System.IO.Path]::GetFileName([string]$spec.file)
        if (!$browserByFile.ContainsKey($leaf)) { $browserByFile[$leaf] = [System.Collections.Generic.List[string]]::new() }
        foreach ($testCase in @($spec.tests)) {
            $status = [string]$testCase.status
            $browserByFile[$leaf].Add($status)
        }
    }
    $features = [ordered]@{}
    $featureMappings = [ordered]@{
        'Authentication, sessions, and CSRF' = @('live-audit.spec.ts')
        'Role authorization and requester privacy' = @('live-audit.spec.ts', 'live-ticket-workflow.spec.ts')
        'Ticket create, assignment, transitions, comments, and history' = @('live-compose.spec.ts', 'live-ticket-workflow.spec.ts')
        'Assets, categories, users, and profile management' = @('live-management.spec.ts')
        'Database-backed persistence and refresh' = @('live-compose.spec.ts', 'live-management.spec.ts', 'live-ticket-workflow.spec.ts')
    }
    foreach ($feature in $featureMappings.Keys) {
        $files = $featureMappings[$feature]
        $states = [System.Collections.Generic.List[string]]::new()
        foreach ($leaf in $files) {
            if (!$browserByFile.ContainsKey($leaf)) { $states.Add('NOT VERIFIED'); continue }
            $fileStates = @($browserByFile[$leaf])
            if ($fileStates | Where-Object { $_ -in @('unexpected', 'timedOut', 'interrupted') }) { $states.Add('FAIL') }
            elseif ($fileStates.Count -gt 0 -and !($fileStates | Where-Object { $_ -eq 'skipped' })) { $states.Add('PASS') }
            else { $states.Add('NOT VERIFIED') }
        }
        $features[$feature] = if ($states -contains 'FAIL') { 'FAIL' } elseif ($states -contains 'NOT VERIFIED') { 'NOT VERIFIED' } else { 'PASS' }
    }
    $features['Ticket deletion and archiving'] = 'NOT IMPLEMENTED'
    $features['Administrative settings and SLA policies'] = 'NOT IMPLEMENTED'
    $features['SLA deadlines and breach reporting'] = 'NOT IMPLEMENTED'
    $features['In-app notifications'] = 'NOT IMPLEMENTED'
    $features['Ticket attachments'] = 'NOT IMPLEMENTED'

    $summary = [ordered]@{
        runId = $runId
        startedUtc = $script:runStarted.ToString('o')
        durationSeconds = $duration
        result = if ($counts.failed -eq 0 -and @($stageResults | Where-Object status -eq 'FAIL').Count -eq 0) { 'PASS' } else { 'FAIL' }
        tests = $counts
        stages = @($stageResults)
        features = $features
        reports = @('summary.json', 'summary.md', 'playwright-report/html/index.html', 'playwright-results.json', 'vitest-results.json', 'logs/')
    }
    $summary | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $reportDir 'summary.json') -Encoding utf8
    $lines = [System.Collections.Generic.List[string]]::new()
    $lines.Add('# OpsDesk automated test report'); $lines.Add('')
    $lines.Add(('- Result: **{0}**' -f $summary.result))
    $lines.Add(('- Tests: **{0} passed, {1} failed, {2} skipped**' -f $counts.passed, $counts.failed, $counts.skipped))
    $lines.Add(('- Duration: **{0} seconds**' -f $duration))
    $lines.Add(('- Run: ``{0}``' -f $runId))
    $lines.Add(''); $lines.Add('## Stages'); $lines.Add('')
    foreach ($stage in $stageResults) {
        $suffix = if ($stage.reason) { ' - ' + [string]$stage.reason } else { '' }
        $stageLine = '- **{0}** {1} ({2}s){3}' -f $stage.status, $stage.name, $stage.durationSeconds, $suffix
        $lines.Add($stageLine)
    }
    $lines.Add(''); $lines.Add('## Feature status'); $lines.Add('')
    foreach ($feature in $features.Keys) {
        $featureLine = '- **{0}** {1}' -f $features[$feature], $feature
        $lines.Add($featureLine)
    }
    $lines.Add(''); $lines.Add('## Artifacts'); $lines.Add('')
    $lines.Add('- Playwright HTML report: `playwright-report/html/index.html`')
    $lines.Add('- Playwright JSON: `playwright-results.json`')
    $lines.Add('- Vitest JSON: `vitest-results.json`')
    $lines.Add('- Maven Surefire/Failsafe XML: `backend/target/*-reports/` (local workspace)')
    $lines.Add('- Logs: `logs/`; Compose service logs are included when the acceptance run fails.')
    $lines | Set-Content -LiteralPath (Join-Path $reportDir 'summary.md') -Encoding utf8
}

$oldEnvironment = @{}
$environmentKeys = @(
    'COMPOSE_PROJECT_NAME', 'OPSDESK_ACCEPTANCE_DB_PASSWORD', 'OPSDESK_ACCEPTANCE_FRONTEND_PORT',
    'OPSDESK_ACCEPTANCE_ADMIN_PASSWORD',
    'OPSDESK_ACCEPTANCE_TECH_PASSWORD', 'OPSDESK_ACCEPTANCE_REQUESTER_PASSWORD',
    'OPSDESK_E2E_BASE_URL', 'OPSDESK_E2E_ADMIN_EMAIL', 'OPSDESK_E2E_ADMIN_PASSWORD',
    'OPSDESK_E2E_TECH_EMAIL', 'OPSDESK_E2E_TECH_PASSWORD', 'OPSDESK_E2E_REQUESTER_EMAIL',
    'OPSDESK_E2E_REQUESTER_PASSWORD', 'OPSDESK_ACCEPTANCE_RUN', 'OPSDESK_TEST_REPORT_DIR'
)
foreach ($key in $environmentKeys) { $oldEnvironment[$key] = [Environment]::GetEnvironmentVariable($key, 'Process') }

try {
    Invoke-Stage 'Frontend dependency install' {
        Invoke-Checked 'npm-ci' 'npm' @('ci', '--no-audit', '--no-fund') (Join-Path $repoRoot 'frontend')
    }

    Invoke-Stage 'Acceptance isolation validation' {
        if (!(Test-Path $composeFile)) { throw 'The separate acceptance Compose file is missing.' }
        if (!(Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Docker CLI is required.' }
        $env:COMPOSE_PROJECT_NAME = $project
        $env:OPSDESK_ACCEPTANCE_DB_PASSWORD = 'validation-only-placeholder'
        $env:OPSDESK_ACCEPTANCE_FRONTEND_PORT = '41739'
        $env:OPSDESK_ACCEPTANCE_ADMIN_PASSWORD = 'validation-only-placeholder'
        $env:OPSDESK_ACCEPTANCE_TECH_PASSWORD = 'validation-only-placeholder'
        $env:OPSDESK_ACCEPTANCE_REQUESTER_PASSWORD = 'validation-only-placeholder'
        $composeConfigArgs = Get-ComposeArgs @('config', '--format', 'json')
        $configLines = & docker @composeConfigArgs 2>$null
        if ($LASTEXITCODE -ne 0) { throw 'Could not render the dedicated acceptance Compose configuration.' }
        $config = ($configLines -join "`n") | ConvertFrom-Json
        Assert-ComposeIsolation $config $project
        $script:isolationValidated = $true
    }

    if (!$AcceptanceOnly) {
        Invoke-Stage 'Backend Maven Wrapper verify' {
            if (Get-Command java -ErrorAction SilentlyContinue) {
                if ($script:isWindowsHost) {
                    Invoke-Checked 'backend-verify' (Join-Path $repoRoot 'backend/mvnw.cmd') @('-B', '-ntp', 'clean', 'verify') (Join-Path $repoRoot 'backend')
                }
                else {
                    Invoke-Checked 'backend-verify' 'sh' @('./mvnw', '-B', '-ntp', 'clean', 'verify') (Join-Path $repoRoot 'backend')
                }
            }
            else {
                $backendPath = (Resolve-Path (Join-Path $repoRoot 'backend')).Path
                Invoke-Checked 'backend-verify' 'docker' @(
                    'run', '--rm', '-v', "${backendPath}:/workspace", '-w', '/workspace',
                    'maven:3.9.9-eclipse-temurin-21', 'sh', './mvnw', '-B', '-ntp', 'clean', 'verify'
                )
            }
        }

        Invoke-Stage 'Frontend unit tests' {
            $jsonPath = Join-Path $reportDir 'vitest-results.json'
            Invoke-Checked 'frontend-unit' 'npm' @('test', '--', '--reporter=json', "--outputFile=$jsonPath") (Join-Path $repoRoot 'frontend')
        }
        Invoke-Stage 'Frontend lint' {
            Invoke-Checked 'frontend-lint' 'npm' @('run', 'lint') (Join-Path $repoRoot 'frontend')
        }
        Invoke-Stage 'Frontend production build' {
            Invoke-Checked 'frontend-build' 'npm' @('run', 'build') (Join-Path $repoRoot 'frontend')
        }
    }

    Invoke-Stage 'Chromium installation' {
        $playwrightInstallArgs = if ($script:isLinuxHost) { @('playwright', 'install', '--with-deps', 'chromium') } else { @('playwright', 'install', 'chromium') }
        Invoke-Checked 'playwright-install' 'npx' $playwrightInstallArgs (Join-Path $repoRoot 'frontend')
    }

    $env:COMPOSE_PROJECT_NAME = $project
    $env:OPSDESK_ACCEPTANCE_DB_PASSWORD = New-RandomSecret
    $env:OPSDESK_ACCEPTANCE_FRONTEND_PORT = [string](Get-FreeLocalPort)
    $env:OPSDESK_ACCEPTANCE_ADMIN_PASSWORD = New-RandomSecret
    $env:OPSDESK_ACCEPTANCE_TECH_PASSWORD = New-RandomSecret
    $env:OPSDESK_ACCEPTANCE_REQUESTER_PASSWORD = New-RandomSecret
    $env:OPSDESK_E2E_BASE_URL = "http://127.0.0.1:$env:OPSDESK_ACCEPTANCE_FRONTEND_PORT"
    $env:OPSDESK_E2E_ADMIN_EMAIL = 'acceptance.admin@opsdesk.test'
    $env:OPSDESK_E2E_ADMIN_PASSWORD = $env:OPSDESK_ACCEPTANCE_ADMIN_PASSWORD
    $env:OPSDESK_E2E_TECH_EMAIL = 'acceptance.tech@opsdesk.test'
    $env:OPSDESK_E2E_TECH_PASSWORD = $env:OPSDESK_ACCEPTANCE_TECH_PASSWORD
    $env:OPSDESK_E2E_REQUESTER_EMAIL = 'acceptance.requester@opsdesk.test'
    $env:OPSDESK_E2E_REQUESTER_PASSWORD = $env:OPSDESK_ACCEPTANCE_REQUESTER_PASSWORD
    $env:OPSDESK_ACCEPTANCE_RUN = '1'
    $env:OPSDESK_TEST_REPORT_DIR = $reportDir
    foreach ($key in @('OPSDESK_ACCEPTANCE_DB_PASSWORD', 'OPSDESK_ACCEPTANCE_ADMIN_PASSWORD', 'OPSDESK_ACCEPTANCE_TECH_PASSWORD', 'OPSDESK_ACCEPTANCE_REQUESTER_PASSWORD', 'OPSDESK_E2E_ADMIN_PASSWORD', 'OPSDESK_E2E_TECH_PASSWORD', 'OPSDESK_E2E_REQUESTER_PASSWORD')) {
        $script:secretValues.Add([Environment]::GetEnvironmentVariable($key, 'Process'))
    }

    Invoke-Stage 'Build isolated Compose images' {
        if (!$script:isolationValidated) { throw 'Compose safety validation failed; no Docker action will run.' }
        Invoke-Checked 'acceptance-compose-build' 'docker' (Get-ComposeArgs @('build'))
    }
    Invoke-Stage 'Start isolated PostgreSQL, backend, and frontend' {
        if (!$script:isolationValidated) { throw 'Compose safety validation failed; no Docker action will run.' }
        if (@($stageResults | Where-Object { $_.name -eq 'Build isolated Compose images' -and $_.status -eq 'PASS' }).Count -eq 0) {
            throw 'Isolated images were not built successfully; services were not started.'
        }
        $script:acceptanceStackMayExist = $true
        Invoke-Checked 'acceptance-compose-up' 'docker' (Get-ComposeArgs @('up', '--detach', '--wait', '--wait-timeout', '300'))
    }
    Invoke-Stage 'Real Chromium acceptance tests' {
        if (@($stageResults | Where-Object { $_.name -eq 'Start isolated PostgreSQL, backend, and frontend' -and $_.status -eq 'PASS' }).Count -eq 0) {
            throw 'Isolated services did not become healthy; Chromium checks were not run.'
        }
        Invoke-Checked 'playwright-acceptance' 'npm' @('run', 'e2e', '--', '--workers=1') (Join-Path $repoRoot 'frontend')
    }
}
finally {
    if ($script:acceptanceStackMayExist -and $script:isolationValidated) {
        $failedStage = @($stageResults | Where-Object { $_.status -eq 'FAIL' }).Count -gt 0
        if ($failedStage) {
            $composeLogPath = Join-Path $logsDir 'acceptance-compose-services.log'
            & docker (Get-ComposeArgs @('logs', '--no-color', '--timestamps')) *> $composeLogPath
            if (Test-Path $composeLogPath) {
                $logText = Protect-Text (Get-Content -Raw $composeLogPath)
                Set-Content -LiteralPath $composeLogPath -Value $logText -Encoding utf8
            }
        }
        try {
            Invoke-Checked 'acceptance-compose-cleanup' 'docker' (Get-ComposeArgs @('down', '--volumes', '--remove-orphans'))
            $stageResults.Add([pscustomobject]@{ name = 'Remove isolated acceptance stack and volume'; status = 'PASS'; durationSeconds = 0; reason = $null })
        }
        catch {
            $stageResults.Add([pscustomobject]@{ name = 'Remove isolated acceptance stack and volume'; status = 'FAIL'; durationSeconds = 0; reason = (Protect-Text $_.Exception.Message) })
        }
    }
    foreach ($key in $environmentKeys) {
        [Environment]::SetEnvironmentVariable($key, $oldEnvironment[$key], 'Process')
    }
    Write-RunReport
}

$summaryPath = Join-Path $reportDir 'summary.md'
Write-Host ''
Write-Host (Get-Content -Raw $summaryPath)
if (@($stageResults | Where-Object status -eq 'FAIL').Count -gt 0) { exit 1 }
exit 0
