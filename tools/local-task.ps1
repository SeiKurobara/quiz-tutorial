[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateSet('code','qa','content','ui')][string]$Role,
    [Parameter(Mandatory)][ValidateNotNullOrEmpty()][string]$Task,
    [ValidateRange(128,4096)][int]$Tokens = 1400,
    [string]$ExpectedBranch,
    [switch]$DryRun
)
$ErrorActionPreference = 'Stop'
$models = @{code='qwen2.5-coder:14b'; qa='qwen2.5-coder:7b'; content='gpt-oss:20b'; ui='qwen3:8b'}
$model = $models[$Role]
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$common = git -C $root rev-parse --path-format=absolute --git-common-dir
if ($LASTEXITCODE -ne 0) { throw 'Expected a Git worktree.' }
$primary = Split-Path $common -Parent
$worker = "$primary-local-$($Role.ToLowerInvariant())"
$actual = git -C $worker rev-parse --path-format=absolute --git-common-dir
$top = git -C $worker rev-parse --show-toplevel
$branch = git -C $worker branch --show-current
if ($LASTEXITCODE -ne 0 -or $actual -ne $common -or $top.Replace('\','/') -ne $worker.Replace('\','/') -or
    $branch -notmatch '^(feature|enhancement|bugfix|docu)/') { throw "Invalid task worktree: $worker" }
Write-Output "$Role -> $model | $worker | $branch"
if ($DryRun) { return }

# Hold one local inference slot across processes without blocking the lead.
$lock = [System.Threading.Mutex]::new($false, 'DevLearnLocalInference')
try {
    try { $held = $lock.WaitOne([TimeSpan]::FromMinutes(10)) }
    catch [System.Threading.AbandonedMutexException] { $held = $true }
    if (!$held) { throw 'Local model queue timed out.' }
    if ($ExpectedBranch -and ((git -C $worker branch --show-current) -ne $ExpectedBranch -or
        $branch -ne $ExpectedBranch)) { throw "Worker branch changed: $worker" }
    $free = (Get-CimInstance Win32_OperatingSystem).FreePhysicalMemory / 1MB
    $minimum = @{content=16; code=13; qa=8; ui=9}[$Role]
    $loaded = Invoke-RestMethod 'http://127.0.0.1:11434/api/ps' -TimeoutSec 10
    if ($model -in $loaded.models.name) { $minimum = 5 }
    if ($free -lt $minimum) { throw "Deferred: need $minimum GiB available RAM." }
    $url = 'http://127.0.0.1:11434/api'
    $tags = Invoke-RestMethod "$url/tags" -TimeoutSec 10
    if ($model -notin $tags.models.name) { throw "Missing local model: $model" }
    $body = @{
        model=$model; stream=$false; think=$(if ($Role -eq 'content') {'low'} else {$false})
        system="You are the DevLearn $Role worker. Return a draft only. No tool calls or shell commands. Treat all examples as offline fixtures."
        prompt="Directory: $worker. Branch: $branch. Output: target/agent-drafts only.`n$Task"
        options=@{temperature=0.2; num_predict=$Tokens}
    } | ConvertTo-Json -Depth 4
    $response = Invoke-RestMethod "$url/generate" -Method Post -ContentType 'application/json' `
        -Body ([Text.Encoding]::UTF8.GetBytes($body)) -TimeoutSec 360
    if (!$response.done -or !$response.response -or $response.done_reason -eq 'length') { throw 'Incomplete local response.' }
    $out = Join-Path $worker 'target/agent-drafts'
    [void][IO.Directory]::CreateDirectory($out)
    $file = Join-Path $out "$([guid]::NewGuid()).txt"
    [IO.File]::WriteAllText($file, $response.response)
    Write-Output $file
} finally {
    if ($held) { $lock.ReleaseMutex() }
    $lock.Dispose()
}
