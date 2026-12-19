# Hamroh: server o'chiq bo'lsa yoqadi, keyin boshqaruv sahifasini dastur oynasida ochadi
$u='http://127.0.0.1:8790/'
function Tirik { try { (Invoke-WebRequest $u -UseBasicParsing -TimeoutSec 2).StatusCode -eq 200 } catch { $false } }
if(-not (Tirik)){
  Start-Process "$PSScriptRoot\Hamroh-ishga-tushir.cmd" -WorkingDirectory $PSScriptRoot -WindowStyle Minimized
  for($i=0;$i -lt 20 -and -not (Tirik);$i++){ Start-Sleep 1 }
}
$c="$env:ProgramFiles\Google\Chrome\Application\chrome.exe"
if(Test-Path $c){ Start-Process $c "--app=$u" } else { Start-Process $u }
