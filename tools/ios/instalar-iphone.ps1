# Instala la app de iPhone (Gym Tracker para iOS) por cable desde Windows.
# Uso (PowerShell, con el iPhone conectado y desbloqueado):
#   powershell -ExecutionPolicy Bypass -File tools\ios\instalar-iphone.ps1
# Requisitos ya preparados en esta PC: WSL con Ubuntu, usbipd-win y xtool dentro de WSL (ver docs/IOS.md).

$ErrorActionPreference = "Stop"
$env:Path = [Environment]::GetEnvironmentVariable("Path", "Machine") + ";" + [Environment]::GetEnvironmentVariable("Path", "User")

$carpeta = "C:\Users\ramon\GymTracker-APK"
$ipa = Join-Path $carpeta "GymTracker-ios.ipa"
$url = "https://github.com/ramon12hjpg-art/Gym-Tracker/releases/download/ios-latest/GymTracker.ipa"

# 1. Descargar la última compilación (la publica GitHub Actions en Releases › ios-latest).
New-Item -ItemType Directory -Force $carpeta | Out-Null
Write-Host "Descargando la última IPA..."
Invoke-WebRequest -Uri $url -OutFile $ipa
Write-Host ("IPA: {0} ({1:N1} MB)" -f $ipa, ((Get-Item $ipa).Length / 1MB))

# 2. Pasar el iPhone (fabricante Apple, 05ac) de Windows a WSL.
$linea = usbipd list | Select-String "05ac:" | Select-Object -First 1
if (-not $linea) { throw "No veo ningún iPhone por USB. Conéctalo, desbloquéalo y toca 'Confiar' en el iPhone." }
$busid = ($linea.ToString().Trim() -split "\s+")[0]
Write-Host "iPhone en el puerto USB $busid"
if ($linea.ToString() -notmatch "Shared|Attached") {
    Write-Host "Compartiendo el USB con WSL (Windows pedirá permiso de administrador una sola vez)..."
    Start-Process usbipd -ArgumentList "bind --busid $busid" -Verb RunAs -Wait
}
wsl -d Ubuntu -- true
usbipd attach --wsl --busid $busid

# 3. Firmar con tu Apple ID e instalar con xtool (dentro de WSL).
$ipaWsl = "/mnt/c/Users/ramon/GymTracker-APK/GymTracker-ios.ipa"
wsl -d Ubuntu -- bash -lc @"
export APPIMAGE_EXTRACT_AND_RUN=1
pgrep -x usbmuxd >/dev/null || usbmuxd
sleep 2
idevice_id -l
if ! xtool auth status 2>/dev/null | grep -qi 'logged in'; then
  echo 'Inicia sesión con tu Apple ID (elige 1: Password si no pagas el programa de desarrollador):'
  xtool auth login
fi
xtool install --usb '$ipaWsl'
"@

# 4. Regresar el USB a Windows.
usbipd detach --busid $busid
Write-Host "Listo. Si es la primera vez: en el iPhone ve a Ajustes > General > VPN y gestión de dispositivos y confía en tu Apple ID."
