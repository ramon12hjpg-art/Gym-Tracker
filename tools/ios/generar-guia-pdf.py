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
      P("Manual de instalación: con Mac o sin Mac", sub)]
s.append(box([P("<b>Repositorio que debes descargar</b>", ParagraphStyle("r", parent=body, textColor=GREEN, spaceAfter=2)),
              P(f'<font name="Consolas" size="11"><link href="{REPO}">{REPO}</link></font>', ParagraphStyle("r2", parent=body, spaceAfter=2)),
              P("Es el único repositorio que necesitas: trae la app y los scripts que la instalan.", ParagraphStyle("r3", parent=small, spaceAfter=0))],
             GREEN_BG, GREEN))
s.append(Spacer(1, 12))

s.append(P("Cómo funciona", h2))
s.append(P("Gym Tracker no está en la App Store. Una computadora tuya prepara la app, la <b>firma con un Apple ID</b> "
           "(así el iPhone sabe quién la instaló) y la pasa al iPhone por cable. No tienes que pagar nada. "
           "Tus entrenamientos se guardan en tu iPhone; la cuenta de la comunidad es opcional."))

s.append(P("Elige tu camino", h2))
rows = [[P("<b>Tienes</b>", small), P("<b>Camino</b>", small), P("<b>Qué Apple ID usar</b>", small)]]
for a, b, c in [
    ("Una Mac", "<b>A · Mac con Xcode</b> (recomendado). Xcode es la herramienta oficial de Apple.", "Tu Apple ID de siempre."),
    ("Una Mac y prisa", "<b>B · Mac sin Xcode</b> (con xtool). Más rápido de preparar, pero no es oficial.", "Uno secundario (ver abajo)."),
    ("Windows o Linux", "<b>C · Sin Mac</b> (con xtool).", "Uno secundario (ver abajo)."),
]:
    rows.append([P(a, ParagraphStyle("e1", parent=body, fontName="Arial-Bold", fontSize=9.5, leading=13, spaceAfter=0)),
                 P(b, ParagraphStyle("e2", parent=body, fontSize=9.5, leading=13, spaceAfter=0)),
                 P(c, ParagraphStyle("e3", parent=body, fontSize=9.5, leading=13, spaceAfter=0))])
t = Table(rows, colWidths=[W * 0.2, W * 0.52, W * 0.28])
t.setStyle(TableStyle([("LINEBELOW", (0, 0), (-1, -1), 0.5, LINE), ("VALIGN", (0, 0), (-1, -1), "TOP"),
                       ("TOPPADDING", (0, 0), (-1, -1), 5), ("BOTTOMPADDING", (0, 0), (-1, -1), 5),
                       ("LEFTPADDING", (0, 0), (-1, -1), 2)]))
s.append(t)
s.append(Spacer(1, 6))
s.append(P("Después de tu camino, todos siguen la <b>parte D</b> (en el iPhone). Usa siempre el mismo camino: si cambias, "
           "el iPhone puede tomarla como otra app, sin tus datos.", small))

s.append(P("Qué necesitas", h2))
s += bullets([
    "Un <b>iPhone con iOS 17 o superior</b> y un cable USB que transmita datos (de preferencia el original).",
    "La computadora con internet. Camino A: una Mac con espacio para Xcode (unos 15 GB).",
    "Un <b>Apple ID</b> gratuito y tu iPhone o número a la mano para el <b>código de verificación</b>.",
    "La primera vez: 30 a 60 minutos (Xcode tarda en descargarse). Después: 2 minutos.",
])

# ---------------- cuenta secundaria
s.append(PageBreak())
s.append(P("¿Qué es eso de la cuenta secundaria?", h2))
s.append(P("Para instalar una app fuera de la App Store, Apple pide <b>firmarla</b> con un Apple ID. Hay dos formas de hacerlo:"))
s += bullets([
    "<b>Con Xcode (camino A)</b>: es el programa oficial de Apple para hacer apps. Escribes tu Apple ID dentro de Xcode, como "
    "en cualquier app de Apple. Es seguro usar <b>tu cuenta de siempre</b>; no necesitas otra.",
    "<b>Con xtool (caminos B y C)</b>: es un programa gratuito hecho por otras personas que imita lo que hace Xcode para "
    "que funcione en Windows y Linux. Para lograrlo le das tu correo y tu contraseña de Apple, y habla con Apple por "
    "caminos <b>no oficiales</b>.",
])
s.append(P("Por eso, con xtool se recomienda usar un <b>Apple ID secundario</b>: una cuenta nueva y vacía que solo sirve para "
           "firmar la app. Si Apple llegara a ver algo raro y bloqueara esa cuenta, tu cuenta principal (fotos, iCloud, "
           "WhatsApp, compras) no se toca."))
s.append(tip("<b>Lo importante:</b> la cuenta secundaria se escribe <b>solo en la computadora</b>, en xtool. Tu iPhone sigue con tu "
             "Apple ID de siempre: no cierras sesión ni cambias nada en el iPhone. Lo único que verás es esa cuenta en "
             "<i>Ajustes › General › VPN y gestión de dispositivos</i>, donde le das Confiar una vez."))
s.append(Spacer(1, 6))
s.append(P("Cómo crear el Apple ID secundario", h3))
s += bullets([
    "En la computadora entra a <link href='https://account.apple.com'>account.apple.com</link> y toca <b>Crear tu Apple ID</b>.",
    "Usa un <b>correo distinto</b> al de tu cuenta principal (puedes crear uno nuevo de Gmail u Outlook).",
    "Para el código de verificación puedes poner <b>tu mismo número de celular</b>.",
    "No hace falta agregar tarjeta ni iniciar sesión en el iPhone con ella.",
    "Ese correo y su contraseña son los que escribes cuando xtool te pida iniciar sesión.",
])
s.append(Spacer(1, 4))
s.append(P("Si usas el camino A (Mac con Xcode), sáltate esta página.", small))

# ---------------- A: Mac con Xcode
s.append(PageBreak())
s.append(P("Camino A · Mac con Xcode (recomendado)", h2))
s.append(step(1, "Instala Xcode", [
    P("Abre la <b>App Store</b> de la Mac, busca <b>Xcode</b> e instálalo (es gratis y pesa mucho; puede tardar). Ábrelo una vez, "
      "acepta la licencia y, si pregunta qué plataformas instalar, deja marcado <b>iOS</b>."),
    P("Si tu Mac no permite la versión más nueva, la App Store te ofrece la última compatible. Si después Xcode dice que no "
      "reconoce la versión de iOS de tu iPhone, hay que actualizar macOS y Xcode.", small)]))
s.append(step(2, "Agrega tu Apple ID a Xcode", [
    P("En Xcode, menú <b>Xcode › Settings…</b> (o <i>Ajustes…</i>) › pestaña <b>Accounts</b> › botón <b>+</b> › <b>Apple ID</b>. "
      "Escribe tu Apple ID de siempre, tu contraseña y el código de verificación. Debe aparecer tu nombre con "
      "<i>(Personal Team)</i>.")]))
s.append(step(3, "Abre Terminal e instala Homebrew y XcodeGen", [
    P("Abre <b>Terminal</b> (Aplicaciones › Utilidades). Si no tienes Homebrew, instálalo con el comando de "
      "<link href='https://brew.sh'>brew.sh</link> y sigue lo que te diga al final. Después:"),
    cmd("brew install xcodegen"),
    P("XcodeGen arma el proyecto de Xcode a partir de los archivos del repositorio.", small)]))
s.append(step(4, "Descarga el repositorio y abre el proyecto", [
    cmd("cd ~\ngit clone https://github.com/ramon12hjpg-art/Gym-Tracker.git\ncd Gym-Tracker\nbash tools/ios/abrir-en-xcode.sh"),
    P("El último comando genera el proyecto y lo abre en Xcode.")]))
s.append(step(5, "Elige tu equipo de firma", [
    P("En Xcode, en la columna izquierda toca <b>GymTracker</b> (el ícono azul de hasta arriba). En el centro elige el "
      "target <b>GymTracker</b> y la pestaña <b>Signing &amp; Capabilities</b>:"),
    *bullets(["Deja marcado <b>Automatically manage signing</b>.",
              "En <b>Team</b> elige <b>tu nombre (Personal Team)</b>."]),
    P("Si sale un error rojo como <i>Failed to register bundle identifier</i> o <i>not available</i>, es que ese ID de paquete "
      "ya lo usa otra persona (por ejemplo, quien te compartió la app). Cierra Xcode y en Terminal corre, cambiando "
      "<i>tunombre</i> por el tuyo, sin espacios ni acentos:"),
    cmd("bash tools/ios/abrir-en-xcode.sh --bundle-id com.ramon.gymtracker.tunombre"),
    P("Luego vuelve a elegir tu Team. Ese ID queda guardado para las siguientes veces.", small)]))
s.append(step(6, "Conecta el iPhone y activa el Modo de desarrollador", [
    P("Conéctalo, desbloquéalo y toca <b>Confiar</b>. Luego en el iPhone: <b>Ajustes › Privacidad y seguridad › Modo de "
      "desarrollador</b> (aparece después de conectarlo a Xcode), actívalo, reinicia y, al encender, toca <b>Activar</b>.")]))
s.append(step(7, "Instala con el botón de Play", [
    P("Arriba en Xcode, junto a <i>GymTracker</i>, elige <b>tu iPhone</b> como destino y presiona el botón de <b>Play</b> "
      "(o Comando + R). La primera vez tarda unos minutos. Si el iPhone dice <i>Desarrollador no confiable</i>, sigue la "
      "<b>parte D</b> y presiona Play otra vez."),
    P("Sigue con la <b>parte D</b>.", small)]))
s.append(tip("<b>Cada 7 días</b> (límite de Apple con cuenta gratuita): conecta el iPhone, abre el proyecto y presiona Play. "
             "<b>Para actualizar</b> a una versión nueva: en Terminal, dentro de la carpeta Gym-Tracker, corre "
             "<font name='Consolas'>git pull</font> y luego <font name='Consolas'>bash tools/ios/abrir-en-xcode.sh</font>; "
             "si Xcode vuelve a pedir el Team, elígelo y presiona Play. Tus datos se conservan."))

# ---------------- B: Mac sin Xcode
s.append(PageBreak())
s.append(P("Camino B · Mac sin Xcode (xtool)", h2))
s.append(P("Descarga la app ya compilada desde GitHub y la firma con xtool. Usa un Apple ID secundario (ver la página de la cuenta secundaria)."))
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
    P("La primera vez te pide iniciar sesión: elige <b>1</b> (Password), escribe el correo y la contraseña de tu Apple ID "
      "secundario y el código de 6 dígitos. Al final debe decir <b>Successfully installed!</b>. Sigue con la <b>parte D</b>.")]))

# ---------------- C: Windows
s.append(PageBreak())
s.append(P("Camino C · Sin Mac: Windows", h2))
s.append(step(1, "Abre PowerShell", [
    P("Abre el menú Inicio, escribe <b>PowerShell</b> y abre <b>Windows PowerShell</b>. Todos los comandos de esta parte "
      "se escriben ahí: cópialos, pégalos con clic derecho y presiona Enter.")]))
s.append(step(2, "Instala Git (si no lo tienes)", [
    cmd("winget install --id Git.Git -e"),
    P("Cuando termine, <b>cierra PowerShell y ábrelo de nuevo</b>. Si <font name='Consolas'>winget</font> no existe, descarga Git "
      "desde <link href='https://git-scm.com/download/win'>git-scm.com/download/win</link> con las opciones por defecto.", small)]))
s.append(step(3, "Descarga el repositorio", [
    cmd("cd $HOME\ngit clone https://github.com/ramon12hjpg-art/Gym-Tracker.git\ncd Gym-Tracker")]))
s.append(step(4, "Prepara la laptop (solo la primera vez)", [
    cmd("powershell -ExecutionPolicy Bypass -File tools\\ios\\preparar-windows.ps1"),
    P("Instala WSL con Ubuntu (un Linux dentro de Windows), usbipd (pasa el USB del iPhone a Ubuntu) y xtool. Cuando "
      "Windows pregunte si permites cambios, toca <b>Sí</b>."),
    P("<b>Si es la primera vez que tu laptop usa WSL</b>, el script se detiene y te dice qué sigue:"),
    *bullets(["Reinicia la laptop si Windows lo pide.",
              "Abre <b>Ubuntu</b> desde el menú Inicio, crea un usuario y una contraseña (al escribir la contraseña no se ve "
              "nada, es normal) y cierra la ventana.",
              "Abre PowerShell otra vez, entra con <font name='Consolas'>cd $HOME\\Gym-Tracker</font> y vuelve a correr el mismo comando."]),
    P("Está listo cuando ves: <i>Listo. Ahora conecta tu iPhone y corre…</i>"),
]))
s.append(step(5, "Conecta el iPhone", [
    P("Conéctalo y desbloquéalo. Cuando pregunte <b>¿Confiar en esta computadora?</b>, toca <b>Confiar</b> y escribe tu código.")]))
s.append(step(6, "Instala la app", [
    cmd("powershell -ExecutionPolicy Bypass -File tools\\ios\\instalar-iphone.ps1"),
    P("Descarga la última versión y la instala. Si Windows pide permiso de administrador, toca <b>Sí</b>.")]))
s.append(step(7, "Inicia sesión con tu Apple ID secundario (solo la primera vez)", [
    P("Verás <font name='Consolas'>Select login mode</font> con dos opciones:"),
    cmd("0: API Key (requires paid Apple Developer Program membership)\n1: Password (works with any Apple ID but uses private APIs)\nChoice (0-1):"),
    *bullets(["Escribe <b>1</b> y Enter.",
              "Escribe el <b>correo de tu Apple ID secundario</b> y Enter.",
              "Escribe su <b>contraseña</b> y Enter (no se ve al escribir).",
              "Escribe el <b>código de 6 dígitos</b> que te llega."]),
    P("Al final debe decir <b>Successfully installed!</b> y luego <i>Listo</i>. Sigue con la <b>parte D</b>.", small)]))

s.append(P("Camino C · Sin Mac: Linux", h2))
s.append(P("En Ubuntu o Debian:"))
s.append(cmd("sudo apt install -y git usbmuxd libimobiledevice-utils libfuse2\n"
             "curl -fL -o xtool \\\n  https://github.com/xtool-org/xtool/releases/latest/download/xtool-$(uname -m).AppImage\n"
             "chmod +x xtool && sudo mv xtool /usr/local/bin/\n"
             "git clone https://github.com/ramon12hjpg-art/Gym-Tracker.git && cd Gym-Tracker\n"
             "bash tools/ios/instalar-iphone.sh"))
s.append(P("En Ubuntu reciente el paquete puede llamarse <font name='Consolas'>libfuse2t64</font>. El inicio de sesión es igual que en Windows.", small))

# ---------------- D: iPhone
s.append(PageBreak())
s.append(P("Parte D · En el iPhone (todos)", h2))
s.append(step(1, "Confía en el Apple ID que firmó la app", [
    P("Abre <b>Ajustes › General › VPN y gestión de dispositivos</b>, toca el Apple ID que usaste (aparece como "
      "<i>Apple Development</i> con el correo) y toca <b>Confiar</b>.")]))
s.append(step(2, "Activa el Modo de desarrollador (si lo pide)", [
    P("Si al abrir la app aparece un aviso de Modo de desarrollador: <b>Ajustes › Privacidad y seguridad › Modo de desarrollador</b>, "
      "actívalo, reinicia el iPhone y, al encender, toca <b>Activar</b>.")]))
s.append(step(3, "Abre Gym Tracker", [
    P("Búscala en tu pantalla de inicio. La primera vez te pide <b>Tus datos</b> (sexo, año de nacimiento, estatura y peso); "
      "se quedan solo en tu iPhone.")]))

s.append(P("Después de instalar", h2))
s.append(warn("<b>La app dura 7 días con un Apple ID gratuito</b> (límite de Apple). Antes de que caduque, conecta el iPhone y "
              "vuelve a instalar: botón Play en Xcode (camino A) o el comando de instalar (caminos B y C). <b>No borres la app</b>: "
              "así tus datos se conservan. Con el programa de desarrollador de Apple (99 USD al año) dura un año."))
s.append(Spacer(1, 8))
s += bullets([
    "<b>Actualizar:</b> caminos B y C, el comando de instalar descarga siempre la última versión (para actualizar también los "
    "scripts corre <font name='Consolas'>git pull</font>). Camino A, ver el recuadro verde de su página.",
    "<b>Pasar tus datos desde Android:</b> en la app de Android ve a Ajustes y exporta un respaldo ZIP. Pásalo al iPhone (Archivos, "
    "iCloud Drive o correo) y en Gym Tracker toca el engrane de Inicio › <b>Importar respaldo</b>. Reemplaza la rutina y el "
    "historial del iPhone por los del respaldo.",
    "<b>Respaldo del iPhone:</b> Ajustes › <b>Exportar respaldo</b> crea un ZIP que puedes guardar en Archivos o iCloud. "
    "Hazlo antes de cambiar de camino o de teléfono.",
    "<b>Desinstalar la app borra sus datos.</b> Si quieres quitarla, primero exporta un respaldo.",
])

s.append(PageBreak())
s.append(P("Problemas comunes", h2))
rows = [[P("<b>Si ves esto</b>", small), P("<b>Haz esto</b>", small)]]
for a, b in [
    ("Xcode: Signing requires a development team", "En Signing &amp; Capabilities elige tu nombre (Personal Team) en Team. Si no aparece, agrega tu Apple ID en Xcode › Settings › Accounts."),
    ("Xcode: Failed to register bundle identifier", "Ese ID ya lo usa otra persona. Corre <font name='Consolas'>abrir-en-xcode.sh --bundle-id com.ramon.gymtracker.tunombre</font> (camino A, paso 5)."),
    ("Xcode no reconoce la versión de iOS del iPhone", "Actualiza Xcode desde la App Store (y macOS si lo pide). En Xcode › Settings › Components descarga la plataforma de iOS."),
    ("Falta XcodeGen", "Corre <font name='Consolas'>brew install xcodegen</font> y vuelve a correr el script."),
    ("No veo ningún iPhone por USB", "Usa un cable que transmita datos, desbloquea el iPhone, toca Confiar y prueba otro puerto USB."),
    ("La ejecución de scripts está deshabilitada (Windows)", "Escribe el comando completo, con <font name='Consolas'>-ExecutionPolicy Bypass</font>, como aparece en esta guía."),
    ("AFCClient.Error.muxError (Windows)", "Instala iTunes desde la Microsoft Store y sigue la nota de la guía de xtool (github.com/xtool-org/xtool, issue 19)."),
    ("Límite de apps (maximum number of apps)", "Con un Apple ID gratuito solo puedes tener 3 apps instaladas así. Borra una que ya no uses."),
    ("La app ya no abre", "Pasaron 7 días. Conecta el iPhone y vuelve a instalar (Play en Xcode o el comando de instalar)."),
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
                        bottomMargin=20 * mm, title="Gym Tracker para iPhone: manual de instalación",
                        author="Gym Tracker", subject="Instalar la app en iPhone con Mac o sin Mac")
doc.build(s, onFirstPage=footer, onLaterPages=footer)
print("ok")
