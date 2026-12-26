import sys
from reportlab.lib.pagesizes import letter
from reportlab.lib.units import mm
from reportlab.lib import colors
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.enums import TA_LEFT
from reportlab.platypus import (SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle, KeepTogether,
                                PageBreak, Preformatted)
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont

F = "/mnt/c/Windows/Fonts/"
pdfmetrics.registerFont(TTFont("Arial", F + "arial.ttf"))
pdfmetrics.registerFont(TTFont("Arial-Bold", F + "arialbd.ttf"))
pdfmetrics.registerFont(TTFont("Arial-Italic", F + "ariali.ttf"))
pdfmetrics.registerFont(TTFont("Consolas", F + "consola.ttf"))
from reportlab.pdfbase.pdfmetrics import registerFontFamily
registerFontFamily("Arial", normal="Arial", bold="Arial-Bold", italic="Arial-Italic", boldItalic="Arial-Bold")

GREEN = colors.HexColor("#15803D")
GREEN_BG = colors.HexColor("#ECFDF3")
INK = colors.HexColor("#1C1917")
MUTED = colors.HexColor("#57534E")
CODE_BG = colors.HexColor("#F5F5F4")
LINE = colors.HexColor("#D6D3D1")
WARN_BG = colors.HexColor("#FFF7ED")
WARN = colors.HexColor("#C2410C")

REPO = "https://github.com/ramon12hjpg-art/Gym-Tracker"

body = ParagraphStyle("body", fontName="Arial", fontSize=10.5, leading=15, textColor=INK, spaceAfter=6)
small = ParagraphStyle("small", parent=body, fontSize=9, leading=12.5, textColor=MUTED)
h1 = ParagraphStyle("h1", fontName="Arial-Bold", fontSize=26, leading=30, textColor=INK, spaceAfter=4)
sub = ParagraphStyle("sub", parent=body, fontSize=13, leading=18, textColor=MUTED, spaceAfter=14)
h2 = ParagraphStyle("h2", fontName="Arial-Bold", fontSize=16, leading=20, textColor=GREEN, spaceBefore=14, spaceAfter=8)
h3 = ParagraphStyle("h3", fontName="Arial-Bold", fontSize=11.5, leading=15, textColor=INK, spaceBefore=4, spaceAfter=3)
bullet = ParagraphStyle("bullet", parent=body, leftIndent=14, bulletIndent=2, spaceAfter=3)
code = ParagraphStyle("code", fontName="Consolas", fontSize=9.5, leading=13, textColor=INK)

W = letter[0] - 40 * mm


def P(t, s=body): return Paragraph(t, s)


def bullets(items):
    return [Paragraph(i, bullet, bulletText="•") for i in items]


def box(flows, bg, border):
    t = Table([[flows]], colWidths=[W])
    t.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, -1), bg), ("BOX", (0, 0), (-1, -1), 0.8, border),
                           ("LEFTPADDING", (0, 0), (-1, -1), 10), ("RIGHTPADDING", (0, 0), (-1, -1), 10),
                           ("TOPPADDING", (0, 0), (-1, -1), 8), ("BOTTOMPADDING", (0, 0), (-1, -1), 8)]))
    return t


def cmd(text):
    t = Table([[Preformatted(text, code)]], colWidths=[W])
    t.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, -1), CODE_BG), ("BOX", (0, 0), (-1, -1), 0.5, LINE),
                           ("LEFTPADDING", (0, 0), (-1, -1), 9), ("TOPPADDING", (0, 0), (-1, -1), 6),
                           ("BOTTOMPADDING", (0, 0), (-1, -1), 6)]))
    return t


def step(n, title, flows):
    num = Table([[Paragraph(f"<b>{n}</b>", ParagraphStyle("n", fontName="Arial-Bold", fontSize=12,
                                                            textColor=colors.white, alignment=1, leading=14))]],
                colWidths=[8 * mm], rowHeights=[8 * mm])
    num.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, -1), GREEN), ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
                             ("ROUNDEDCORNERS", [4, 4, 4, 4])]))
    head = Table([[num, Paragraph(title, h3)]], colWidths=[11 * mm, W - 11 * mm])
    head.setStyle(TableStyle([("VALIGN", (0, 0), (-1, -1), "MIDDLE"), ("LEFTPADDING", (0, 0), (-1, -1), 0)]))
    return KeepTogether([head, Spacer(1, 3)] + flows + [Spacer(1, 8)])


def tip(text): return box([P(text, ParagraphStyle("t", parent=body, spaceAfter=0))], GREEN_BG, colors.HexColor("#86EFAC"))
def warn(text): return box([P(text, ParagraphStyle("w", parent=body, spaceAfter=0))], WARN_BG, colors.HexColor("#FDBA74"))


s = []
s += [P("Gym Tracker para iPhone", h1),
      P("Guía de instalación desde tu laptop, paso a paso", sub)]
s.append(box([P("<b>Repositorio que debes descargar</b>", ParagraphStyle("r", parent=body, textColor=GREEN, spaceAfter=2)),
              P(f'<font name="Consolas" size="11"><link href="{REPO}">{REPO}</link></font>', ParagraphStyle("r2", parent=body, spaceAfter=2)),
              P("Es el único repositorio que necesitas: trae la app y los scripts que la instalan.", ParagraphStyle("r3", parent=small, spaceAfter=0))],
             GREEN_BG, GREEN))
s.append(Spacer(1, 12))

s.append(P("Cómo funciona", h2))
s.append(P("Gym Tracker no está en la App Store. En su lugar, tu laptop descarga la app desde GitHub, la <b>firma con tu "
           "propio Apple ID</b> y la instala en tu iPhone por cable. No necesitas una Mac ni pagar nada. "
           "Tus datos se quedan en tu iPhone; la app no tiene servidores ni pide cuenta para funcionar."))

s.append(P("Qué necesitas", h2))
s += bullets([
    "Un <b>iPhone con iOS 17 o superior</b> y un cable USB que transmita datos (de preferencia el original).",
    "Una <b>laptop con Windows 10/11, macOS o Linux</b>, con internet.",
    "Un <b>Apple ID</b>. Sirve uno gratuito. Te recomendamos uno <b>secundario</b> solo para esto: con cuentas "
    "gratuitas, la herramienta de instalación (xtool) usa accesos no oficiales de Apple.",
    "Tener a la mano tus dispositivos Apple o tu número para recibir el <b>código de verificación</b> de Apple.",
    "De 20 a 30 minutos la primera vez (Windows puede pedir reiniciar). Las siguientes veces, 2 minutos.",
])
s.append(Spacer(1, 4))
s.append(P("Sigue la parte de tu sistema (Windows, Mac o Linux) y después la parte 4, que es para todos.", small))

# ---------------- Windows
s.append(PageBreak())
s.append(P("Parte 1 · Windows", h2))
s.append(step(1, "Abre PowerShell", [
    P("Abre el menú Inicio, escribe <b>PowerShell</b> y abre <b>Windows PowerShell</b>. Todos los comandos de esta parte "
      "se escriben ahí: cópialos, pégalos con clic derecho y presiona Enter.")]))
s.append(step(2, "Instala Git (si no lo tienes)", [
    P("Git sirve para descargar el repositorio. Si ya lo tienes, salta este paso."),
    cmd("winget install --id Git.Git -e"),
    P("Cuando termine, <b>cierra PowerShell y ábrelo de nuevo</b>. Si <font name='Consolas'>winget</font> no existe en tu "
      "laptop, descarga Git desde <link href='https://git-scm.com/download/win'>git-scm.com/download/win</link> e instálalo con las opciones por defecto.", small)]))
s.append(step(3, "Descarga el repositorio", [
    cmd("cd $HOME\ngit clone https://github.com/ramon12hjpg-art/Gym-Tracker.git\ncd Gym-Tracker"),
    P("Esto crea la carpeta <b>Gym-Tracker</b> dentro de tu carpeta de usuario.", small)]))
s.append(step(4, "Prepara la laptop (solo la primera vez)", [
    cmd("powershell -ExecutionPolicy Bypass -File tools\\ios\\preparar-windows.ps1"),
    P("Instala WSL con Ubuntu (un Linux dentro de Windows), usbipd (para pasar el USB del iPhone a Ubuntu) y xtool "
      "(la herramienta que firma e instala la app). Cuando Windows pregunte si permites cambios, toca <b>Sí</b>."),
    P("<b>Si es la primera vez que tu laptop usa WSL</b>, el script se detiene y te dice qué sigue:"),
    *bullets(["Reinicia la laptop si Windows lo pide.",
              "Abre <b>Ubuntu</b> desde el menú Inicio, crea un usuario y una contraseña (pueden ser cualquiera; al escribir "
              "la contraseña no se ve nada, es normal) y cierra la ventana.",
              "Abre PowerShell otra vez, entra a la carpeta con <font name='Consolas'>cd $HOME\\Gym-Tracker</font> y vuelve a correr el "
              "mismo comando de este paso."]),
    P("Está listo cuando ves: <i>Listo. Ahora conecta tu iPhone y corre…</i>"),
]))
s.append(step(5, "Conecta el iPhone", [
    P("Conéctalo con el cable y desbloquéalo. Cuando el iPhone pregunte <b>¿Confiar en esta computadora?</b>, toca "
      "<b>Confiar</b> y escribe el código de tu iPhone.")]))
s.append(step(6, "Instala la app", [
    cmd("powershell -ExecutionPolicy Bypass -File tools\\ios\\instalar-iphone.ps1"),
    P("Descarga la última versión de la app y la instala. La primera vez Windows vuelve a pedir permiso de administrador "
      "(para compartir el USB con Ubuntu): toca <b>Sí</b>. La primera vez también te pide iniciar sesión: sigue el paso 7.")]))
s.append(step(7, "Inicia sesión con tu Apple ID (solo la primera vez)", [
    P("Verás <font name='Consolas'>Select login mode</font> con dos opciones:"),
    cmd("0: API Key (requires paid Apple Developer Program membership)\n1: Password (works with any Apple ID but uses private APIs)\nChoice (0-1):"),
    *bullets(["Escribe <b>1</b> y Enter (salvo que pagues el programa de desarrollador de Apple).",
              "Escribe tu <b>correo del Apple ID</b> y Enter.",
              "Escribe tu <b>contraseña</b> y Enter (no se ve al escribir).",
              "Escribe el <b>código de 6 dígitos</b> que te llega a tus dispositivos Apple o por SMS."]),
    P("Tus datos solo se envían a Apple. Al final debe decir <b>Successfully installed!</b> y luego <i>Listo</i>."),
    P("Sigue con la <b>parte 4</b>.", small)]))

# ---------------- Mac
s.append(PageBreak())
s.append(P("Parte 2 · Mac", h2))
s.append(step(1, "Abre Terminal", [P("Abre <b>Terminal</b> (Aplicaciones › Utilidades). Ahí se escriben los comandos.")]))
s.append(step(2, "Instala Homebrew y xtool", [
    P("Si no tienes Homebrew, instálalo con el comando que aparece en <link href='https://brew.sh'>brew.sh</link>. Después:"),
    cmd("brew install xtool-org/tap/xtool")]))
s.append(step(3, "Descarga el repositorio", [
    cmd("cd ~\ngit clone https://github.com/ramon12hjpg-art/Gym-Tracker.git\ncd Gym-Tracker"),
    P("Si la Mac pide instalar las herramientas de línea de comandos para usar git, acepta y vuelve a correr el comando.", small)]))
s.append(step(4, "Conecta el iPhone", [P("Conéctalo, desbloquéalo y toca <b>Confiar</b> en el iPhone.")]))
s.append(step(5, "Instala la app", [
    cmd("bash tools/ios/instalar-iphone.sh"),
    P("La primera vez te pide iniciar sesión: elige <b>1</b>, escribe tu Apple ID, tu contraseña y el código de 6 dígitos "
      "(igual que el paso 7 de Windows). Sigue con la <b>parte 4</b>.")]))

s.append(P("Parte 3 · Linux", h2))
s.append(P("En Ubuntu o Debian:"))
s.append(cmd("sudo apt install -y git usbmuxd libimobiledevice-utils libfuse2\n"
             "curl -fL -o xtool \\\n  https://github.com/xtool-org/xtool/releases/latest/download/xtool-$(uname -m).AppImage\n"
             "chmod +x xtool && sudo mv xtool /usr/local/bin/\n"
             "git clone https://github.com/ramon12hjpg-art/Gym-Tracker.git && cd Gym-Tracker\n"
             "bash tools/ios/instalar-iphone.sh"))
s.append(P("En Ubuntu reciente el paquete puede llamarse <font name='Consolas'>libfuse2t64</font>. El inicio de sesión es igual que en Mac.", small))

# ---------------- iPhone
s.append(PageBreak())
s.append(P("Parte 4 · En el iPhone (todos)", h2))
s.append(step(1, "Confía en tu Apple ID", [
    P("Abre <b>Ajustes › General › VPN y gestión de dispositivos</b>, toca tu Apple ID (aparece como <i>Apple Development</i> "
      "con tu correo) y toca <b>Confiar</b>.")]))
s.append(step(2, "Activa el Modo de desarrollador (si lo pide)", [
    P("Si al abrir la app aparece un aviso de Modo de desarrollador: <b>Ajustes › Privacidad y seguridad › Modo de desarrollador</b>, "
      "actívalo, reinicia el iPhone y, al encender, toca <b>Activar</b>.")]))
s.append(step(3, "Abre Gym Tracker", [P("Búscala en tu pantalla de inicio con el ícono de la mancuerna. ¡Listo!")]))

s.append(P("Después de instalar", h2))
s.append(warn("<b>La app dura 7 días con un Apple ID gratuito</b> (es un límite de Apple). Antes de que caduque, conecta el iPhone y "
              "corre otra vez el comando de instalar (paso 6 en Windows, paso 5 en Mac). <b>No borres la app</b>: así tus datos se conservan. "
              "Con el programa de desarrollador de Apple (99 USD al año) dura un año."))
s.append(Spacer(1, 8))
s += bullets([
    "<b>Actualizar a una versión nueva:</b> el mismo comando de instalar descarga siempre la última versión. Para actualizar también "
    "los scripts, en la carpeta Gym-Tracker corre <font name='Consolas'>git pull</font>.",
    "<b>Pasar tus datos desde la app de Android:</b> en Android ve a Ajustes y exporta un respaldo ZIP. Pásalo al iPhone (Archivos, "
    "iCloud Drive o correo). En el iPhone abre Gym Tracker, toca el engrane de Inicio › <b>Importar respaldo de Android</b>. Reemplaza "
    "la rutina y el historial del iPhone por los del respaldo.",
    "<b>Desinstalar la app borra sus datos.</b> Si quieres quitarla, primero guarda lo que necesites.",
])

s.append(PageBreak())
s.append(P("Problemas comunes", h2))
rows = [[P("<b>Si ves esto</b>", small), P("<b>Haz esto</b>", small)]]
for a, b in [
    ("No veo ningún iPhone por USB", "Usa un cable que transmita datos, desbloquea el iPhone, toca Confiar y prueba otro puerto USB."),
    ("La ejecución de scripts está deshabilitada", "Escribe el comando completo, con <font name='Consolas'>-ExecutionPolicy Bypass</font>, como aparece en esta guía."),
    ("Ubuntu no ve el iPhone", "Desconecta y vuelve a conectar el iPhone, desbloquéalo y corre otra vez el comando de instalar."),
    ("AFCClient.Error.muxError", "Instala iTunes desde la Microsoft Store y sigue la nota de la guía de instalación de xtool (github.com/xtool-org/xtool, issue 19)."),
    ("Error 404 al descargar la app", "La app todavía no está publicada. Espera un poco y avisa a quien te compartió la guía."),
    ("Límite de apps (maximum number of apps)", "Con un Apple ID gratuito solo puedes tener 3 apps instaladas así. Borra una que ya no uses."),
    ("La app ya no abre", "Pasaron 7 días. Conecta el iPhone y corre otra vez el comando de instalar."),
]:
    rows.append([P(a, ParagraphStyle("c1", parent=body, fontName="Arial-Bold", fontSize=9.5, leading=13, spaceAfter=0)),
                 P(b, ParagraphStyle("c2", parent=body, fontSize=9.5, leading=13, spaceAfter=0))])
t = Table(rows, colWidths=[W * 0.36, W * 0.64])
t.setStyle(TableStyle([("LINEBELOW", (0, 0), (-1, -1), 0.5, LINE), ("VALIGN", (0, 0), (-1, -1), "TOP"),
                       ("TOPPADDING", (0, 0), (-1, -1), 5), ("BOTTOMPADDING", (0, 0), (-1, -1), 5),
                       ("LEFTPADDING", (0, 0), (-1, -1), 2)]))
s.append(t)


def footer(canvas, doc):
    canvas.saveState()
    canvas.setFont("Arial", 8)
    canvas.setFillColor(MUTED)
    canvas.drawString(20 * mm, 12 * mm, "Gym Tracker · Instalación en iPhone · " + REPO)
    canvas.drawRightString(letter[0] - 20 * mm, 12 * mm, f"Página {doc.page}")
    canvas.restoreState()


doc = SimpleDocTemplate(sys.argv[1], pagesize=letter, leftMargin=20 * mm, rightMargin=20 * mm, topMargin=18 * mm,
                        bottomMargin=20 * mm, title="Gym Tracker para iPhone: guía de instalación",
                        author="Gym Tracker", subject="Instalar la app en iPhone desde una laptop")
doc.build(s, onFirstPage=footer, onLaterPages=footer)
print("ok")
