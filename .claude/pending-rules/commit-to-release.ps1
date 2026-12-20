# 대기 규칙 파일(.claude/pending-rules/queue.md, git 미추적)의 규칙 교정을 정식 규칙 파일로 옮겨 release에 커밋 1개로 올림
# - 작업 스케줄러 JustAppPendingRulesCommit(install-schedule.ps1로 등록)가 매일 04:00 실행, 사용자가 "규칙 커밋"이라고 하면 에이전트가 직접 실행
# - 교정은 대기 파일에서 `- `로 시작하는 줄과 그 아래 들여쓴 줄 묶음. 시작 때 떠 둔 교정 가운데 release에 올라간 것만 지워, 실행 중 새로 적힌 교정은 남음
# - claude -p는 워크트리에서 반영·커밋만 하고, 리베이스·머지·정리는 이 스크립트가 함
# - 실패하면 대기 파일을 그대로 두고 디스코드로 알림(휴대폰 알림 포함)
param(
    # 시험용: 커밋까지만 하고 머지·대기 파일 정리를 하지 않음(브랜치·워크트리는 남김)
    [switch]$NoMerge,
    # 시험용: 다른 대기 파일을 읽음
    [string]$PendingPath
)

$ErrorActionPreference = 'Stop'
$utf8 = New-Object Text.UTF8Encoding $false
[Console]::OutputEncoding = $utf8

# 기본 체크아웃: 워크트리 안의 사본으로 실행해도 공용 git 폴더의 부모
$repo = Split-Path -Parent ((& git -C $PSScriptRoot rev-parse --path-format=absolute --git-common-dir).Trim())
if (-not $PendingPath) { $PendingPath = Join-Path $repo '.claude\pending-rules\queue.md' }
$logDirectory = Join-Path $env:LOCALAPPDATA 'JustAppPendingRules'
New-Item -ItemType Directory -Force -Path $logDirectory | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmm'
$logPath = Join-Path $logDirectory 'commit.log'
$claudePath = Join-Path $env:USERPROFILE '.local\bin\claude.exe'
$notifyScript = 'C:\Users\ljh77\home-agent\post-message.mjs'

function Write-Log([string]$Message) {
    [IO.File]::AppendAllText($logPath, "$((Get-Date).ToString('yyyy-MM-dd HH:mm:ss')) $Message`r`n", $utf8)
}

function Send-Discord([string]$Message, [switch]$Mention) {
    try {
        $file = Join-Path $logDirectory 'message.txt'
        [IO.File]::WriteAllText($file, $Message, $utf8)
        $arguments = @('--no-warnings', $notifyScript, '--file', $file)
        if ($Mention) { $arguments += '--mention' }
        $output = (& (Get-Command node).Source @arguments 2>&1) -join ' '
        Write-Log "discord: exit=$LASTEXITCODE $output"
    } catch { Write-Log "discord failed: $($_.Exception.Message)" }
}

# 대기 파일의 교정 묶음(`- ` 줄 + 들여쓴 이어지는 줄) 목록
function Get-PendingEntries([string]$Path) {
    $entries = New-Object System.Collections.Generic.List[string]
    if (-not (Test-Path -LiteralPath $Path)) { return ,$entries }
    $current = $null
    foreach ($line in [IO.File]::ReadAllLines($Path, $utf8)) {
        if ($line -match '^- ') {
            if ($null -ne $current) { $entries.Add($current) }
            $current = $line
        } elseif ($null -ne $current -and $line -match '^\s+\S') {
            $current += "`n" + $line
        } else {
            if ($null -ne $current) { $entries.Add($current); $current = $null }
        }
    }
    if ($null -ne $current) { $entries.Add($current) }
    return ,$entries
}

function Invoke-Git([string]$Directory, [string[]]$Arguments) {
    # git이 stderr에 쓰는 진행 문구를 Windows PowerShell이 오류로 바꿔 Stop에 걸리지 않게 함
    $ErrorActionPreference = 'Continue'
    $output = (& git -C $Directory @Arguments 2>&1) -join "`n"
    [pscustomobject]@{ Exit = $LASTEXITCODE; Output = $output }
}

# 겹쳐 실행 방지
$mutex = New-Object Threading.Mutex($false, 'Global\JustAppPendingRulesCommit')
if (-not $mutex.WaitOne(0)) { Write-Log 'another run is in progress, skip'; exit 0 }

$worktree = $null
$branch = $null
try {
    $entries = Get-PendingEntries $PendingPath
    if ($entries.Count -eq 0) { Write-Log 'no pending entries'; exit 0 }
    Write-Log "start: $($entries.Count) entries from $PendingPath"

    # 작업 워크트리
    $branch = "fix/pending-rules-$stamp"
    $worktree = Join-Path $repo ".claude\worktrees\pending-rules-$stamp"
    $add = Invoke-Git $repo @('worktree', 'add', '-b', $branch, $worktree, 'release')
    if ($add.Exit -ne 0) { throw "worktree add failed: $($add.Output)" }

    # claude -p 지시: commit-prompt.md + 번호 붙인 교정 목록
    $instructions = [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'commit-prompt.md'), $utf8)
    $list = for ($i = 0; $i -lt $entries.Count; $i++) { "$($i + 1). $($entries[$i] -replace '^- ', '')" }
    $prompt = "$instructions`n## 작업 자리`n`n- 워크트리: $worktree`n- 브랜치: $branch`n`n## 교정 목록`n`n$($list -join "`n")`n"
    $promptPath = Join-Path $logDirectory "$stamp-prompt.txt"
    $outputPath = Join-Path $logDirectory "$stamp-output.txt"
    $errorPath = Join-Path $logDirectory "$stamp-error.txt"
    [IO.File]::WriteAllText($promptPath, $prompt, $utf8)

    # ORCA_* 환경 변수가 남으면 Orca 훅이 이 실행을 Orca 터미널 세션으로 보고 휴대폰 완료 알림을 보냄
    Get-ChildItem env: | Where-Object { $_.Name -match '^ORCA_' } | ForEach-Object { Remove-Item "env:$($_.Name)" }
    $arguments = @('-p', '--effort', 'high', '--permission-mode', 'bypassPermissions', '--output-format', 'text')
    $process = Start-Process -FilePath $claudePath -ArgumentList $arguments -WorkingDirectory $worktree -RedirectStandardInput $promptPath -RedirectStandardOutput $outputPath -RedirectStandardError $errorPath -WindowStyle Hidden -PassThru
    # Handle을 한 번 읽어 두지 않으면 끝난 뒤 ExitCode가 비어 있음
    $null = $process.Handle
    if (-not $process.WaitForExit(60 * 60 * 1000)) { & taskkill.exe /T /F /PID $process.Id | Out-Null; throw 'claude -p did not finish in 60 min' }
    $output = if (Test-Path $outputPath) { [IO.File]::ReadAllText($outputPath, $utf8).Trim() } else { '' }
    Write-Log "claude: exit=$($process.ExitCode) output=$($output.Length) chars"

    # 결과 줄
    $resultLine = ($output -split "`n" | Where-Object { $_ -match '^RESULT:' } | Select-Object -Last 1)
    $appliedLine = ($output -split "`n" | Where-Object { $_ -match '^APPLIED:' } | Select-Object -Last 1)
    $skippedLine = ($output -split "`n" | Where-Object { $_ -match '^SKIPPED:' } | Select-Object -Last 1)
    if ($resultLine -notmatch '^RESULT: OK (\S+)') { throw "claude result: $resultLine" }
    $commit = $Matches[1]
    $applied = @(([regex]::Matches([string]$appliedLine, '\d+')) | ForEach-Object { [int]$_.Value } | Where-Object { $_ -ge 1 -and $_ -le $entries.Count })

    if ($commit -ne 'none') {
        $count = (Invoke-Git $worktree @('rev-list', '--count', 'release..HEAD')).Output.Trim()
        if ($count -ne '1') { throw "expected 1 commit on $branch, found $count" }
        if ($NoMerge) { Write-Log "no-merge: left $branch at $worktree"; Write-Output $output; exit 0 }

        # 리베이스 후 이어 붙이기, 두 번 밀리면 머지 커밋
        $null = Invoke-Git $repo @('pull', '--ff-only', 'origin', 'release')
        $merged = $false
        for ($try = 0; $try -lt 2 -and -not $merged; $try++) {
            $rebase = Invoke-Git $worktree @('rebase', 'release')
            if ($rebase.Exit -ne 0) { $null = Invoke-Git $worktree @('rebase', '--abort'); throw "rebase failed: $($rebase.Output)" }
            $head = (Invoke-Git $repo @('symbolic-ref', '--short', 'HEAD')).Output.Trim()
            if ($head -ne 'release') { throw "default checkout is on $head, not release" }
            if (Test-Path (Join-Path $repo '.git\MERGE_HEAD')) { throw 'another merge is in progress in the default checkout' }
            $merged = (Invoke-Git $repo @('merge', '--ff-only', $branch)).Exit -eq 0
        }
        if (-not $merged) {
            $staged = (Invoke-Git $repo @('diff', '--cached', '--name-only')).Output.Trim()
            if ($staged) { throw "staged files in the default checkout block --no-ff: $staged" }
            $noff = Invoke-Git $repo @('merge', '--no-ff', '--no-edit', $branch)
            if ($noff.Exit -ne 0) { $null = Invoke-Git $repo @('merge', '--abort'); throw "merge failed: $($noff.Output)" }
        }
        $commit = (Invoke-Git $worktree @('rev-parse', '--short', 'HEAD')).Output.Trim()
        Write-Log "merged $branch as $commit"
    }

    # 올라간 교정만 대기 파일에서 지움(실행 중 새로 적힌 교정은 남음)
    if ($applied.Count -gt 0) {
        $remaining = (Get-PendingEntries $PendingPath) | Where-Object { $applied -notcontains ($entries.IndexOf($_) + 1) }
        $text = if ($remaining) { (@($remaining) -join "`n") + "`n" } else { '' }
        [IO.File]::WriteAllText($PendingPath, $text, $utf8)
    }
    Write-Log "done: commit=$commit applied=$($applied -join ',') $skippedLine"
    $summary = "📝 대기 규칙 옮기기: 교정 $($applied.Count)개를 release에 올렸습니다(커밋 $commit)."
    if ($skippedLine -match '^SKIPPED:\s*\S') {
        Send-Discord "$summary`n건너뛴 교정이 대기 규칙 파일에 남아 있습니다.`n$skippedLine" -Mention
    } else {
        Send-Discord $summary
    }
} catch {
    Write-Log "failed: $($_.Exception.Message)"
    Send-Discord "📝 대기 규칙 옮기기가 실패했습니다. 대기 규칙 파일은 그대로 두었습니다.`n$($_.Exception.Message)`n-# 로그: $logPath" -Mention
    exit 1
} finally {
    # 머지했거나 커밋이 없으면 워크트리·브랜치 정리, 실패로 커밋만 남았으면 브랜치는 남김
    if ($worktree -and -not $NoMerge -and (Test-Path $worktree)) {
        $null = Invoke-Git $repo @('worktree', 'remove', '--force', $worktree)
        $null = Invoke-Git $repo @('branch', '-d', $branch)
    }
    $mutex.ReleaseMutex()
}
