[CmdletBinding()]
param(
    [Parameter(Mandatory)][ValidateSet('code','qa','content','ui','automation','cloud-review','cloud-research',
        'cloud-editor','cloud-qa','cloud-validation','cloud-build','cloud-docs')][string]$Role,
    [Parameter(Mandatory)][ValidateNotNullOrEmpty()][string]$Task,
    [ValidateRange(128,4096)][int]$Tokens = 512,
    [string]$ExpectedBranch,
    [switch]$DryRun
)
$ErrorActionPreference = 'Stop'
$suffix = if ($Role -like 'cloud-*') { $Role } else { "local-$Role" }
$suffix = $suffix.ToLowerInvariant()
if (!$ExpectedBranch) {
    $common = git -C $PSScriptRoot rev-parse --path-format=absolute --git-common-dir
    if ($LASTEXITCODE) { throw 'Expected a Git worktree.' }
    $ExpectedBranch = git -C "$(Split-Path $common -Parent)-$suffix" branch --show-current
    if ($LASTEXITCODE) { throw 'Missing worker branch.' }
}
$action = if ($DryRun) { 'check' } else { 'run' }
$job = @{worker=$suffix; branch=$ExpectedBranch; task=$Task}
$OutputEncoding = [Text.UTF8Encoding]::new($false)
ConvertTo-Json -InputObject @($job) -Compress | python -B "$PSScriptRoot/team.py" $action --tokens $Tokens
if ($LASTEXITCODE -eq 2) { throw 'Deferred: inspect team.py status for a deferred or blocked task.' }
if ($LASTEXITCODE) { throw 'Local dispatch failed. Inspect team.py status before retrying.' }
