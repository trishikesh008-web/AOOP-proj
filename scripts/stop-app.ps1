# Stops a locally started SlotSnap jar (development helper).
Get-CimInstance Win32_Process |
  Where-Object { $_.CommandLine -like '*slotsnap-backend-1.0.0.jar*' } |
  ForEach-Object { Stop-Process -Id $_.ProcessId -Force }
