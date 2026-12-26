"""Genera app/src/main/assets/social/rutinas_base.json: rutinas recomendadas incluidas en la app.

Uso:  python -I tools/social/build_base_routines.py
Los ejercicios se escriben por su nombre en español del catálogo (tools/catalog/catalogo_es.tsv);
el script busca su clave y su grupo, y falla si alguno no existe. Cada rutina usa el mismo formato
que el archivo para compartir rutinas (gymtracker-rutina), así se importa con el mismo código.
"""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
TSV = ROOT / "tools" / "catalog" / "catalogo_es.tsv"
OUT = ROOT / "app" / "src" / "main" / "assets" / "social" / "rutinas_base.json"
TYPES = {"R": "REPS", "T": "TIME", "D": "DISTANCE"}


def catalog():
    by_name = {}
    for line in TSV.read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        cols = line.split("\t")
        ident, name, group, kind = cols[0], cols[1], cols[2], cols[3]
        key = re.sub(r"[^a-z0-9]", "_", ident.lower())
        by_name[name] = {"name": name, "group": group, "type": TYPES.get(kind, "REPS"), "key": key}
    return by_name


L, M, X, J, V, S = 1, 2, 3, 4, 5, 6

# (id, título, descripción, objetivo, nivel, énfasis, {día: [ejercicios]})
# énfasis: "general", "pierna_gluteo" (más pierna y glúteo) o "torso" (más torso).
ROUTINES = [
    ("cuerpo_completo_3", "Cuerpo completo 3 días",
     "Para empezar: todo el cuerpo en cada sesión, con ejercicios básicos. 3 series de 10 a 12 "
     "repeticiones, descansando 1 a 2 minutos. Sube el peso cuando completes todas las series.",
     "musculo", "principiante", "general", {
         L: ["Prensa", "Press de banca con mancuernas", "Jalón al pecho", "Elevaciones laterales", "Plancha"],
         X: ["Sentadilla goblet", "Remo en polea", "Press con mancuernas sentado", "Curl femoral acostado", "Crunch"],
         V: ["Peso muerto rumano con mancuernas", "Press en máquina", "Remo con mancuerna", "Curl con mancuernas", "Extensión en polea"],
     }),
    ("gluteo_pierna_3", "Glúteo y pierna 3 días (principiante)",
     "Cuerpo completo con más trabajo de glúteo y pierna. 3 series de 10 a 15 repeticiones. Ideal si "
     "tu prioridad es la parte baja del cuerpo.",
     "musculo", "principiante", "pierna_gluteo", {
         L: ["Hip thrust", "Prensa", "Curl femoral sentado", "Jalón al pecho", "Elevaciones laterales"],
         X: ["Sentadilla goblet", "Abducción en máquina", "Remo en polea", "Press con mancuernas sentado", "Plancha"],
         V: ["Peso muerto rumano con mancuernas", "Zancada hacia atrás", "Patada de glúteo", "Press de banca con mancuernas", "Crunch"],
     }),
    ("torso_pierna_4", "Torso / Pierna 4 días",
     "Dos días de torso y dos de pierna. 3 a 4 series de 8 a 12 repeticiones. Buena opción después de "
     "unos meses entrenando.",
     "musculo", "intermedio", "general", {
         L: ["Press de banca", "Remo con barra", "Press de hombro con mancuernas", "Jalón al pecho", "Curl con barra", "Extensión en polea"],
         M: ["Sentadilla", "Peso muerto rumano", "Extensión de cuádriceps", "Curl femoral acostado", "Elevación de talones de pie", "Crunch en polea"],
         J: ["Press inclinado con mancuernas", "Remo en polea", "Elevaciones laterales", "Dominadas", "Curl martillo", "Press francés"],
         V: ["Prensa", "Hip thrust", "Zancadas", "Curl femoral sentado", "Elevación de talones sentado", "Elevaciones de piernas"],
     }),
    ("gluteo_pierna_4", "Glúteo y pierna 4 días",
     "Dos días de pierna con enfoque en glúteo y dos de torso. 3 a 4 series de 8 a 15 repeticiones.",
     "musculo", "intermedio", "pierna_gluteo", {
         L: ["Hip thrust", "Peso muerto rumano", "Curl femoral sentado", "Abducción en máquina", "Patada de glúteo"],
         M: ["Jalón al pecho", "Press de banca con mancuernas", "Remo en polea", "Elevaciones laterales", "Extensión en polea"],
         J: ["Sentadilla", "Sentadilla búlgara", "Extensión de cuádriceps", "Puente de glúteo con barra", "Elevación de talones de pie"],
         V: ["Remo con mancuerna", "Press de hombro con mancuernas", "Pájaros", "Curl con mancuernas", "Plancha"],
     }),
    ("torso_5", "Torso enfocado 5 días",
     "Más volumen para pecho, espalda y brazos, sin descuidar la pierna. 3 a 4 series de 8 a 12.",
     "musculo", "intermedio", "torso", {
         L: ["Press de banca", "Press inclinado con mancuernas", "Pec deck", "Elevaciones laterales", "Extensión en polea"],
         M: ["Dominadas", "Remo con barra", "Remo en polea", "Face pull", "Curl con barra"],
         X: ["Sentadilla", "Peso muerto rumano", "Prensa", "Curl femoral acostado", "Elevación de talones de pie"],
         J: ["Press militar", "Press de banca con mancuernas", "Elevación lateral en polea", "Fondos en paralelas", "Press francés"],
         V: ["Jalón al pecho", "Remo con mancuerna", "Pájaros", "Curl martillo", "Curl predicador"],
     }),
    ("empuje_jalon_pierna_6", "Empuje / Jalón / Pierna 6 días",
     "La clásica división en tres, dos veces por semana. Mucho volumen: para quien ya tiene experiencia "
     "y puede recuperarse bien. 3 a 4 series de 6 a 12.",
     "musculo", "avanzado", "general", {
         L: ["Press de banca", "Press militar", "Press inclinado con mancuernas", "Elevaciones laterales", "Extensión en polea con cuerda"],
         M: ["Peso muerto", "Dominadas", "Remo en polea", "Face pull", "Curl con barra", "Curl martillo"],
         X: ["Sentadilla", "Prensa", "Peso muerto rumano", "Curl femoral sentado", "Elevación de talones de pie"],
         J: ["Press de hombro con mancuernas", "Press de banca con mancuernas", "Cruce de poleas", "Elevación lateral en polea", "Press francés"],
         V: ["Remo con barra", "Jalón al pecho", "Remo con mancuerna", "Pájaros", "Curl inclinado con mancuernas"],
         S: ["Sentadilla hack", "Hip thrust", "Sentadilla búlgara", "Curl femoral acostado", "Elevación de talones sentado"],
     }),
    ("fuerza_3", "Fuerza básica 3 días",
     "Los cuatro básicos con pocas repeticiones y peso alto: 4 a 5 series de 3 a 6, descansando 2 a 3 "
     "minutos. Aprende bien la técnica antes de cargar mucho.",
     "fuerza", "intermedio", "general", {
         L: ["Sentadilla", "Press de banca", "Remo con barra", "Plancha"],
         X: ["Peso muerto", "Press militar", "Dominadas", "Crunch en polea"],
         V: ["Sentadilla", "Press de banca", "Peso muerto rumano", "Elevaciones de piernas"],
     }),
    ("perder_grasa_3", "Perder grasa 3 días",
     "Cuerpo completo en circuito: haz un ejercicio tras otro con poco descanso (30 a 45 segundos), 3 "
     "vueltas de 12 a 15 repeticiones. Agrega 20 a 30 minutos de caminata o cardio al terminar.",
     "grasa", "principiante", "general", {
         L: ["Sentadilla goblet", "Lagartijas", "Remo con mancuerna", "Zancadas", "Plancha"],
         X: ["Prensa", "Jalón al pecho", "Press con mancuernas sentado", "Puente de glúteo", "Crunch"],
         V: ["Peso muerto rumano con mancuernas", "Press de banca con mancuernas", "Remo en polea", "Zancada hacia atrás", "Elevaciones de piernas"],
     }),
    ("salud_2", "Salud y constancia 2 días",
     "Lo mínimo que más rinde: dos sesiones de cuerpo completo por semana. 2 a 3 series de 10 a 12, sin "
     "llegar al fallo. Perfecta si tienes poco tiempo.",
     "salud", "principiante", "general", {
         L: ["Prensa", "Press en máquina", "Jalón al pecho", "Hiperextensiones", "Plancha"],
         J: ["Sentadilla goblet", "Remo en polea", "Press con mancuernas sentado", "Puente de glúteo", "Crunch"],
     }),
]


def main():
    cat = catalog()
    missing = []
    out = []
    for ident, title, desc, goal, level, emphasis, days in ROUTINES:
        shared_days = []
        for day in range(1, 8):
            names = days.get(day, [])
            exercises = []
            for n in names:
                e = cat.get(n)
                if e is None:
                    missing.append(f"{ident}: {n}")
                    continue
                exercises.append(e)
            groups = []
            for e in exercises:
                if e["group"] not in groups:
                    groups.append(e["group"])
            shared_days.append({"day": day, "groups": groups, "exercises": exercises})
        out.append({
            "id": ident, "title": title, "description": desc, "goal": goal, "level": level,
            "emphasis": emphasis, "days": len(days),
            "routine": {"format": "gymtracker-rutina", "version": 1, "author": "Gym Tracker", "days": shared_days},
        })
    if missing:
        sys.exit("No están en el catálogo:\n  " + "\n  ".join(missing))
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps({"version": 1, "routines": out}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"{len(out)} rutinas -> {OUT.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
