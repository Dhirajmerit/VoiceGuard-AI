$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$py = Join-Path $root "ai-engine\.venv\Scripts\python.exe"
$jar = Join-Path $root "backend\target\voiceguard-backend-0.0.1-SNAPSHOT.jar"
$aiLog = Join-Path $root "tests\ai-engine-live.log"
$aiErr = Join-Path $root "tests\ai-engine-live.err.log"
$beLog = Join-Path $root "tests\backend-live.log"
$beErr = Join-Path $root "tests\backend-live.err.log"

$aiProc = $null
$beProc = $null

try {
    $aiProc = Start-Process -FilePath $py -ArgumentList "-m", "uvicorn", "app.main:app", "--host", "127.0.0.1", "--port", "8001" -WorkingDirectory (Join-Path $root "ai-engine") -RedirectStandardOutput $aiLog -RedirectStandardError $aiErr -PassThru -WindowStyle Hidden
    $beProc = Start-Process -FilePath "java" -ArgumentList "-jar", $jar, "--spring.profiles.active=dev", "--voiceguard.ai-engine.enabled=true", "--voiceguard.ai-engine.base-url=http://127.0.0.1:8001", "--server.port=8080" -WorkingDirectory (Join-Path $root "backend") -RedirectStandardOutput $beLog -RedirectStandardError $beErr -PassThru -WindowStyle Hidden

    $deadline = (Get-Date).AddSeconds(60)
    $ready = $false
    while ((Get-Date) -lt $deadline) {
        try {
            $aiHealth = Invoke-RestMethod -Uri "http://127.0.0.1:8001/health" -TimeoutSec 2
            $beHealth = Invoke-RestMethod -Uri "http://127.0.0.1:8080/actuator/health" -TimeoutSec 2
            if ($aiHealth.status -eq "ok" -and $beHealth.status -eq "UP") {
                $ready = $true
                break
            }
        } catch {
            Start-Sleep -Milliseconds 500
        }
    }

    if (-not $ready) {
        Write-Output "--- AI ERR ---"
        if (Test-Path $aiErr) { Get-Content $aiErr -Tail 30 }
        Write-Output "--- BE LOG ---"
        if (Test-Path $beLog) { Get-Content $beLog -Tail 40 }
        Write-Output "--- BE ERR ---"
        if (Test-Path $beErr) { Get-Content $beErr -Tail 30 }
        throw "Live VoiceGuard stack did not become healthy within 60s"
    }

    Write-Output "=== RUNNING ADVERSARIAL & ACCURACY SUITE ==="
    & $py (Join-Path $root "tests\adversarial\run_adversarial_suite.py") --base-url "http://127.0.0.1:8080" --dataset (Join-Path $root "dataset\evaluation\voiceguard_eval_dataset.json") --output (Join-Path $root "tests\adversarial\adversarial_results.json")
    if ($LASTEXITCODE -ne 0) { throw "Adversarial suite failed with exit code $LASTEXITCODE" }

    Write-Output "=== RUNNING PERFORMANCE BENCHMARK (200 conversations, 8 workers) ==="
    & $py (Join-Path $root "tests\performance\run_benchmark.py") --base-url "http://127.0.0.1:8080" --dataset (Join-Path $root "dataset\evaluation\voiceguard_eval_dataset.json") --count 200 --workers 8 --output (Join-Path $root "tests\performance\benchmark_results.json")
    if ($LASTEXITCODE -ne 0) { throw "Performance benchmark failed with exit code $LASTEXITCODE" }
}
finally {
    if ($beProc -and -not $beProc.HasExited) { Stop-Process -Id $beProc.Id -Force }
    if ($aiProc -and -not $aiProc.HasExited) { Stop-Process -Id $aiProc.Id -Force }
    Remove-Item -Force -ErrorAction SilentlyContinue $aiLog, $aiErr, $beLog, $beErr
}
