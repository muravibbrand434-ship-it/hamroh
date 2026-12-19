# Hamroh suhbat ilovasi: server ochiq bolmasa yoqadi, keyin ilovani ochadi
$u='http://127.0.0.1:8790/'
function Tirik { try { (Invoke-WebRequest $u -UseBasicParsing -TimeoutSec 2).StatusCode -eq 200 } catch { $false } }
if(-not (Tirik)){
  Start-Process "$PSScriptRoot\Hamroh-ishga-tushir.cmd" -WorkingDirectory $PSScriptRoot -WindowStyle Minimized
  for($i=0;$i -lt 20 -and -not (Tirik);$i++){ Start-Sleep 1 }
}
# Ovozli suhbatli yangi ilova. Eskisiga qaytish: pastdagi qatorni "$PSScriptRoot\Hamroh.exe" ga almashtiring
Start-Process "$PSScriptRoot\ilova\muhit\Scripts\pythonw.exe" -ArgumentList "`"$PSScriptRoot\ilova\hamroh_pc.py`"" -WorkingDirectory "$PSScriptRoot\ilova"
