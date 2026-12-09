# Starts the project-local PostgreSQL cluster used for development and tests.
# A private cluster (port 5540) keeps SlotSnap isolated from any PostgreSQL service
# already installed on the machine.
#
# Prefers the pinned PostgreSQL 16 binaries in .tools/pg16 (downloaded by
# scripts/bootstrap-tools.ps1); falls back to an installed PostgreSQL 18.
$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$data = Join-Path $root '.pgdata2'
$port = 5540
$localBin = Join-Path $root '.tools\pg16\pgsql\bin'
$bin = if (Test-Path (Join-Path $localBin 'postgres.exe')) { $localBin } else { 'C:\Program Files\PostgreSQL\18\bin' }
$psql = Join-Path $bin 'psql.exe'

# PostgreSQL child processes crash with 0xC0000142 when Git/MSYS DLLs are on PATH.
$env:PATH = "C:\Windows\System32;C:\Windows;$bin"
$env:PGCONNECT_TIMEOUT = '5'

if (-not (Test-Path (Join-Path $bin 'postgres.exe'))) {
  Write-Error "PostgreSQL not found at $bin. Run scripts/bootstrap-tools.ps1 or use docker compose."
}

function Test-Ready {
  try {
    $out = & $psql -h 127.0.0.1 -p $port -U postgres -d postgres -tAc 'select 1' 2>$null
    return ($out -eq '1')
  } catch { return $false }
}

if (-not (Test-Ready)) {
  if (-not (Test-Path (Join-Path $data 'PG_VERSION'))) {
    if (Test-Path $data) {
      Remove-Item -Recurse -Force $data -ErrorAction SilentlyContinue
    }
    Write-Host "Initializing cluster in $data ..."
    & (Join-Path $bin 'initdb.exe') -D $data -U postgres -A trust -E UTF8 --locale=C | Out-Null
  }
  $log = Join-Path $data 'server.log'
  $outLog = Join-Path $data 'server.out.log'
  Write-Host "Starting PostgreSQL on 127.0.0.1:$port ..."
  Start-Process -FilePath (Join-Path $bin 'postgres.exe') `
    -ArgumentList '-D', $data, '-p', $port, '-c', 'listen_addresses=127.0.0.1' `
    -RedirectStandardError $log -RedirectStandardOutput $outLog -WindowStyle Hidden
  $ready = $false
  for ($i = 0; $i -lt 30; $i++) {
    Start-Sleep -Seconds 1
    if (Test-Ready) { $ready = $true; break }
  }
  if (-not $ready) {
    Get-Content $log -Tail 15 -ErrorAction SilentlyContinue
    throw "PostgreSQL did not become ready on port $port"
  }
}

& $psql -h 127.0.0.1 -p $port -U postgres -d postgres -c "DO `$`$ BEGIN IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname='slotsnap') THEN CREATE ROLE slotsnap LOGIN PASSWORD 'slotsnap' SUPERUSER; END IF; END `$`$;" | Out-Null

$databases = & $psql -h 127.0.0.1 -p $port -U postgres -d postgres -tAc "select datname from pg_database"
foreach ($db in @('slotsnap', 'slotsnap_test')) {
  if ($databases -notcontains $db) {
    & (Join-Path $bin 'createdb.exe') -h 127.0.0.1 -p $port -U postgres -O slotsnap $db
  }
}

$check = & $psql -h 127.0.0.1 -p $port -U slotsnap -d slotsnap -tAc 'select 1'
if ($check -ne '1') { Write-Error 'PostgreSQL bootstrap failed' }
Write-Host "PostgreSQL ready: jdbc:postgresql://127.0.0.1:$port/slotsnap (user slotsnap / password slotsnap)"
