# Stops the project-local PostgreSQL cluster (port 5540).
$root = Split-Path -Parent $PSScriptRoot
$data = Join-Path $root '.pgdata2'
$localBin = Join-Path $root '.tools\pg16\pgsql\bin'
$bin = if (Test-Path (Join-Path $localBin 'pg_ctl.exe')) { $localBin } else { 'C:\Program Files\PostgreSQL\18\bin' }
$env:PATH = "C:\Windows\System32;C:\Windows;$bin"
if (Test-Path (Join-Path $data 'postmaster.pid')) {
  & (Join-Path $bin 'pg_ctl.exe') -D $data -m fast stop
} else {
  Write-Host 'Cluster is not running.'
}
