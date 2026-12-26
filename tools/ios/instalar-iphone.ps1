# Instala Gym Tracker en un iPhone por cable desde Windows.
# Antes, una sola vez: tools\ios\preparar-windows.ps1
# Uso (PowerShell, con el iPhone conectado y desbloqueado):
#   powershell -ExecutionPolicy Bypass -File tools\ios\instalar-iphone.ps1
# Opcional: -Ipa C:\ruta\GymTracker.ipa para instalar un archivo propio en vez de la última versión.

param([string]$Ipa = "")

$ErrorActionPreference = "Stop"
$distro = "Ubuntu"

# Ejecuta un script de bash dentro de Ubuntu como root. Se pasa por archivo porque PowerShell 5.1
# estropea las comillas al mandar texto largo a wsl.exe.
function Invoke-Ubuntu([string]$script) {
    $tmp = Join-Path $env:TEMP "gymtracker-wsl.sh"
    [IO.File]::WriteAllText($tmp, ($script -replace "`r", ""), (New-Object Text.UTF8Encoding($false)))
    $ruta = (wsl -d $distro -- wslpath -a ($tmp -replace "\\", "/")).Trim()
    wsl -d $distro -u root -- bash $ruta
}
$env:Path = [Environment]::GetEnvironmentVariable("Path", "Machine") + ";" + [Environment]::GetEnvironmentVariable("Path", "User")
$url = "https://github.com/ramon12hjpg-art/Gym-Tracker/releases/download/ios-latest/GymTracker.ipa"

if (-not (Get-Command usbipd -ErrorAction SilentlyContinue)) {
    throw "Falta usbipd. Corre primero: powershell -ExecutionPolicy Bypass -File tools\ios\preparar-windows.ps1"
}

# 1. La app: la última compilación publicada en GitHub (Releases > ios-latest), o el archivo indicado.
if (-not $Ipa) {
    $Ipa = Join-Path $env:TEMP "GymTracker.ipa"
    Write-Host "Descargando la última versión de la app..."
    Invoke-WebRequest -Uri $url -OutFile $Ipa
}
if (-not (Test-Path $Ipa)) { throw "No encuentro el archivo $Ipa" }
Write-Host ("App: {0} ({1:N1} MB)" -f $Ipa, ((Get-Item $Ipa).Length / 1MB))

# 2. Pasar el iPhone (fabricante Apple, 05ac) de Windows a Ubuntu.
$linea = usbipd list | Select-String "05ac:" | Select-Object -First 1
if (-not $linea) { throw "No veo ningún iPhone por USB. Conéctalo, desbloquéalo y toca 'Confiar' en el iPhone." }
$busid = ($linea.ToString().Trim() -split "\s+")[0]
Write-Host "iPhone en el puerto USB $busid"
if ($linea.ToString() -notmatch "Shared|Attached") {
    Write-Host "Compartiendo el USB con Ubuntu (Windows pedirá permiso de administrador una sola vez)..."
    Start-Process usbipd -ArgumentList "bind --busid $busid" -Verb RunAs -Wait
}
wsl -d $distro -- true
if ($linea.ToString() -notmatch "Attached") { usbipd attach --wsl --busid $busid }

# 3. Firmar con tu Apple ID e instalar con xtool.
$ipaWsl = (wsl -d $distro -- wslpath -a ($Ipa -replace "\\", "/")).Trim()
try {
    $bash = @"
export APPIMAGE_EXTRACT_AND_RUN=1
pgrep -x usbmuxd >/dev/null || usbmuxd
sleep 3
if ! idevice_id -l | grep -q .; then echo 'Ubuntu no ve el iPhone. Desbloquéalo, toca Confiar y vuelve a intentar.'; exit 1; fi
if ! xtool auth status 2>/dev/null | grep -qi 'logged in'; then
  echo ''
  echo 'Inicia sesión con TU Apple ID. Si no pagas el programa de desarrollador de Apple, elige 1 (Password).'
  xtool auth login
fi
xtool install --usb '$ipaWsl'
"@
    Invoke-Ubuntu $bash
    if ($LASTEXITCODE -ne 0) { throw "La instalación no terminó (código $LASTEXITCODE)." }
} finally {
    # 4. Regresar el USB a Windows.
    usbipd detach --busid $busid 2>$null
}

Write-Host ""
Write-Host "Listo. La primera vez, en el iPhone:"
Write-Host "  - Ajustes > General > VPN y gestión de dispositivos: confía en tu Apple ID."
Write-Host "  - Si lo pide: Ajustes > Privacidad y seguridad > Modo de desarrollador (activar y reiniciar)."
Write-Host "Con un Apple ID gratuito la app dura 7 días; vuelve a correr este script para renovarla (tus datos se conservan)."
