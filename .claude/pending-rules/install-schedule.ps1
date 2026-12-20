# 대기 규칙 옮기기(commit-to-release.ps1)를 작업 스케줄러 JustAppPendingRulesCommit로 등록(매일 04:00, 놓치면 켜진 뒤 바로 실행)
# - 기본 체크아웃의 commit-to-release.ps1을 가리키므로 기본 체크아웃(release)에서 실행
$script = Join-Path $PSScriptRoot 'commit-to-release.ps1'
$action = New-ScheduledTaskAction -Execute 'C:\Windows\System32\conhost.exe' -Argument "--headless C:\Windows\System32\WindowsPowerShell\v1.0\powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$script`""
$trigger = New-ScheduledTaskTrigger -Daily -At 4:00
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -ExecutionTimeLimit (New-TimeSpan -Hours 2) -DontStopIfGoingOnBatteries -AllowStartIfOnBatteries
Register-ScheduledTask -TaskName 'JustAppPendingRulesCommit' -Action $action -Trigger $trigger -Settings $settings -Force | Out-Null
Get-ScheduledTask -TaskName 'JustAppPendingRulesCommit' | Select-Object TaskName, State
