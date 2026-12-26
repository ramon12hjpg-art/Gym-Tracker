# Prepara una laptop con Windows para instalar Gym Tracker en un iPhone por cable. Se corre UNA vez.
# Uso (PowerShell, desde la carpeta del repositorio):
#   powershell -ExecutionPolicy Bypass -File tools\ios\preparar-windows.ps1
# Instala: WSL con Ubuntu, usbipd-win (pasa el USB del iPhone a WSL) y, dentro de Ubuntu,
# usbmuxd/libimobiledevice y xtool (firma e instala la app con tu Apple ID).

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

function Update-Path {
    $env:Path = [Environment]::GetEnvironmentVariable("Path", "Machine") + ";" + [Environment]::GetEnvironmentVariable("Path", "User")
}

# 1. WSL con Ubuntu
$lista = (wsl -l -q 2>$null) -replace "`0", ""
if (-not ($lista -match "^$distro")) {
    Write-Host "Instalando WSL con Ubuntu (Windows pedirá permiso de administrador)..."
    Start-Process wsl -ArgumentList "--install -d $distro --no-launch" -Verb RunAs -Wait
    Write-Host ""
    Write-Host "Siguiente:"
    Write-Host "  1. Reinicia la laptop si Windows lo pide."
    Write-Host "  2. Abre 'Ubuntu' desde el menú Inicio una vez, crea un usuario y una contraseña y cierra la ventana."
    Write-Host "  3. Vuelve a correr este script."
    exit 0
}

# 2. usbipd-win
Update-Path
if (-not (Get-Command usbipd -ErrorAction SilentlyContinue)) {
    Write-Host "Instalando usbipd-win..."
    winget install --exact --id dorssel.usbipd-win --accept-source-agreements --accept-package-agreements --silent
    Update-Path
}

# 3. Herramientas dentro de Ubuntu (como root, para no pedir contraseña)
Write-Host "Instalando usbmuxd y xtool dentro de Ubuntu (tarda unos minutos)..."
$bash = @'
set -e
export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
apt-get install -y -qq usbmuxd libimobiledevice-utils curl >/dev/null
apt-get install -y -qq libfuse2t64 >/dev/null 2>&1 || apt-get install -y -qq libfuse2 >/dev/null 2>&1 || true
curl -fsSL "https://github.com/xtool-org/xtool/releases/latest/download/xtool-$(uname -m).AppImage" -o /usr/local/bin/xtool
chmod +x /usr/local/bin/xtool
APPIMAGE_EXTRACT_AND_RUN=1 xtool --version
'@
Invoke-Ubuntu $bash

Write-Host ""
Write-Host "Listo. Ahora conecta tu iPhone y corre:"
Write-Host "  powershell -ExecutionPolicy Bypass -File tools\ios\instalar-iphone.ps1"
