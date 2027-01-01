[CmdletBinding()]
param(
    [ValidateSet('code','qa','content','ui','automation')][string]$Role,
    [string]$Branch,
    [string]$Task,
    [ValidateRange(128,4096)][int]$Tokens = 512,
    [switch]$Run
)
$ErrorActionPreference = 'Stop'
# Independent drafts only. A separate lead review is required before queuing dependent work.
$queue = Join-Path (git -C $PSScriptRoot rev-parse --path-format=absolute --git-common-dir) 'devlearn-drafts'
[void][IO.Directory]::CreateDirectory($queue)
function Save-JobState($item, $file) {
    $tmp = "$file.tmp"
    [IO.File]::WriteAllText($tmp, ($item | ConvertTo-Json))
    if ([IO.File]::Exists($file)) { [IO.File]::Replace($tmp, $file, "$file.bak") }
    else { [IO.File]::Move($tmp, $file) }
}
if ($Task) {
    if (!$Role -or !$Branch) { throw 'Specify -Role and -Branch for a new task.' }
    $id = [guid]::NewGuid().ToString()
    Save-JobState ([pscustomobject]@{
        id=$id; role=$Role; branch=$Branch; task=$Task; tokens=$Tokens
        state='pending'; attempts=0; error=''; draft=''
    }) (Join-Path $queue "$id.json")
}
$lock = [IO.File]::Open((Join-Path $queue 'worker.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
try {
    foreach ($file in Get-ChildItem $queue -Filter '*.json' | Sort-Object CreationTimeUtc) {
        $job = [IO.File]::ReadAllText($file.FullName) | ConvertFrom-Json
        if ($Run -and $job.state -eq 'running') {
            $job.state = 'blocked'
            $job.error = 'Interrupted. Reconcile the dispatcher receipt before resubmitting.'
            Save-JobState $job $file.FullName
        }
        if ($Run -and $job.state -in 'pending','deferred') {
            if ($job.attempts -lt 2) {
                $job.state = 'running'
                $job.attempts++
                Save-JobState $job $file.FullName
                try {
                    $result = & "$PSScriptRoot/local-task.ps1" -Role $job.role -ExpectedBranch $job.branch `
                        -Task $job.task -Tokens $job.tokens
                    $draft = $result[-1]
                    if (!(Test-Path -LiteralPath $draft -PathType Leaf)) { throw 'Missing draft.' }
                    $job.draft = Join-Path $queue "$($job.id).txt"
                    [IO.File]::Copy($draft, $job.draft, $true)
                    $job.state = 'review'
                    $job.error = ''
                } catch {
                    $job.error = $_.Exception.Message
                    if ($job.error -like 'Deferred:*') {
                        $job.state = 'blocked'
                    }
                }
            }
            if ($job.state -eq 'running') { $job.state = 'failed' }
            Save-JobState $job $file.FullName
        }
        $job | Select-Object id,role,state,attempts,error,draft
    }
} finally { $lock.Dispose() }
