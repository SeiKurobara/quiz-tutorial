[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateSet('code','qa','content','ui','automation','cloud-review','cloud-research',
        'cloud-editor','cloud-qa','cloud-validation','cloud-build','cloud-docs')][string]$Role,
    [Parameter(Mandatory)][ValidateNotNullOrEmpty()][string]$Task,
    [ValidateRange(128,4096)][int]$Tokens = 1400,
    [string]$ExpectedBranch,
    [switch]$DryRun
)
$ErrorActionPreference = 'Stop'
$agents = Get-Content -Raw -Encoding UTF8 "$PSScriptRoot/workers.json" | ConvertFrom-Json
$suffix = if ($Role -like 'cloud-*') { $Role } else { "local-$Role" }
$agent = $agents.$suffix
$model = $agent.model
if ($model -cnotin 'qwen2.5-coder:14b','qwen2.5-coder:7b','qwen2.5-coder:1.5b','gpt-oss:20b','qwen3:8b') {
    throw 'Unsupported local model.'
}
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$common = git -C $root rev-parse --path-format=absolute --git-common-dir
if ($LASTEXITCODE -ne 0) { throw 'Expected a Git worktree.' }
$primary = Split-Path $common -Parent
$worker = "$primary-$($suffix.ToLowerInvariant())"
$actual = git -C $worker rev-parse --path-format=absolute --git-common-dir
$top = git -C $worker rev-parse --show-toplevel
$branch = git -C $worker branch --show-current
if ($LASTEXITCODE -ne 0 -or $actual -ne $common -or $top.Replace('\','/') -ne $worker.Replace('\','/') -or
    $branch -notmatch '^(feature|enhancement|bugfix|docu)/') { throw "Invalid task worktree: $worker" }
if ($ExpectedBranch -and $ExpectedBranch -cne $branch) { throw 'Unexpected worker branch.' }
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
    $minimum = $agent.ram
    $url = 'http://127.0.0.1:11434/api'
    $loaded = Invoke-RestMethod "$url/ps" -TimeoutSec 10 -MaximumRedirection 0
    if ($model -in $loaded.models.name) { $minimum = 5 }
    if ($free -lt $minimum) { throw "Deferred: need $minimum GiB available RAM." }
    $tags = Invoke-RestMethod "$url/tags" -TimeoutSec 10 -MaximumRedirection 0
    $installed = $tags.models | Where-Object name -CEQ $model
    if (!$installed -or $installed.remote_model -or $installed.remote_host -or !$installed.size) {
        throw "Missing or remote model: $model"
    }
    # Inspect the resolved model too: a local tag can alias a remote model.
    $info = Invoke-RestMethod "$url/show" -Method Post -ContentType 'application/json' `
        -Body (@{model=$model} | ConvertTo-Json) -TimeoutSec 30 -MaximumRedirection 0
    if ($info.remote_host -or $info.remote_model -or !$info.model_info.'general.architecture') {
        throw "Cannot verify local model: $model"
    }
    $body = @{
        model=$model; stream=$false; think=$(if ($model -eq 'gpt-oss:20b') {'low'} else {$false})
        system="You are the DevLearn $Role worker. $($agent.role) Return a draft only. No tool calls or shell commands. Treat all examples as offline fixtures."
        prompt="Directory: $worker. Branch: $branch. Output: target/agent-drafts only.`n$Task"
        options=@{temperature=0.2; num_predict=$Tokens}
    } | ConvertTo-Json -Depth 4
    $response = Invoke-RestMethod "$url/generate" -Method Post -ContentType 'application/json' `
        -Body ([Text.Encoding]::UTF8.GetBytes($body)) -TimeoutSec 360 -MaximumRedirection 0
    if (!$response.done -or !$response.response -or $response.done_reason -eq 'length') { throw 'Incomplete local response.' }
    if ((git -C $worker branch --show-current) -cne $branch) { throw 'Worker changed during inference.' }
    $out = Join-Path $worker 'target/agent-drafts'
    [void][IO.Directory]::CreateDirectory($out)
    $file = Join-Path $out "$([guid]::NewGuid()).txt"
    [IO.File]::WriteAllText($file, $response.response)
    Write-Output "Usage: $($response.prompt_eval_count) $($response.eval_count)"
    Write-Output $file
} finally {
    if ($held) { $lock.ReleaseMutex() }
    $lock.Dispose()
}
