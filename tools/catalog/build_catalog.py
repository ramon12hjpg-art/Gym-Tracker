"""Genera el catálogo de ejercicios y el mapa anatómico que van dentro de la app.

Fuentes (descargadas a una carpeta de trabajo, NO se suben al repositorio):
  - free-exercise-db (dominio público, Unlicense): https://github.com/yuhonas/free-exercise-db
  - react-native-body-highlighter (MIT): https://github.com/HichamELBSI/react-native-body-highlighter

Uso:
  python -I build_catalog.py <carpeta_trabajo> <carpeta_assets_app>

<carpeta_trabajo> debe tener exercises.json, body/bodyFront.ts, body/bodyBack.ts y
body/SvgMaleWrapper.tsx. Las fotos se descargan a <carpeta_trabajo>/img y luego se reducen con
ImageShrink.java (JDK de Android Studio) a <carpeta_assets_app>/exercises/<id>/0.jpg y 1.jpg.
"""
import json
import os
import re
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
RAW_BASE = "https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises/"
CATALOG_VERSION = 2

EQUIPMENT = {
    "barbell": "BARRA", "dumbbell": "MANCUERNA", "cable": "POLEA", "machine": "MAQUINA",
    "body only": "PESO_CORPORAL", "e-z curl bar": "BARRA_Z", "kettlebells": "PESA_RUSA",
    "other": "OTRO",
}


def load_tsv():
    rows = []
    with open(os.path.join(HERE, "catalogo_es.tsv"), encoding="utf-8") as f:
        for line in f:
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            src, name, group, kind, legacy, steps = line.split("\t")
            rows.append(dict(src=src, name=name, group=group, type="TIME" if kind == "T" else "REPS",
                             legacy=legacy or None, steps=steps.split("|")))
    return rows


def equipment_for(src_id, ex):
    if "smith" in src_id.lower():
        return "SMITH"
    if any(w in src_id.lower() for w in ("leverage", "lying_machine")):
        return "MAQUINA"
    return EQUIPMENT.get(ex.get("equipment") or "other", "OTRO")


def download(url, path):
    if os.path.exists(path) and os.path.getsize(path) > 0:
        return
    # curl usa los certificados del sistema (el Python de MSYS no los encuentra).
    subprocess.run(["curl", "-sSfL", "-m", "60", "-o", path, url], check=True)


def build_catalog(work, assets):
    source = {x["id"]: x for x in json.load(open(os.path.join(work, "exercises.json"), encoding="utf-8"))}
    img_raw = os.path.join(work, "img")
    entries = []
    for row in load_tsv():
        ex = source[row["src"]]
        key = row["src"].lower().replace("-", "_")
        key = re.sub(r"[^a-z0-9_]", "", key)
        # Solo se descargan las fotos que todavía no están en la app.
        if not os.path.exists(os.path.join(assets, "exercises", key, "0.jpg")):
            raw_dir = os.path.join(img_raw, key)
            os.makedirs(raw_dir, exist_ok=True)
            for i, rel in enumerate(ex["images"][:2]):
                download(RAW_BASE + rel.replace(" ", "%20"), os.path.join(raw_dir, f"{i}.jpg"))
        entries.append({
            "key": key,
            "name": row["name"],
            "group": row["group"],
            "type": row["type"],
            "equipment": equipment_for(row["src"], ex),
            "primary": ex["primaryMuscles"],
            "secondary": [m for m in ex["secondaryMuscles"] if m not in ex["primaryMuscles"]],
            "steps": row["steps"],
            "images": min(2, len(ex["images"])),
            **({"legacyName": row["legacy"]} if row["legacy"] else {}),
        })
    keys = [e["key"] for e in entries]
    assert len(keys) == len(set(keys)), "claves repetidas"
    out_dir = os.path.join(assets, "catalog")
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, "exercises.json"), "w", encoding="utf-8") as f:
        json.dump({"version": CATALOG_VERSION, "exercises": entries}, f, ensure_ascii=False, separators=(",", ":"))
    # Reducir fotos con Java (sin dependencias de Python).
    if not os.path.isdir(img_raw):
        print(f"{len(entries)} ejercicios (sin fotos nuevas)")
        return
    java = os.path.join(os.environ.get("JAVA_HOME", ""), "bin", "java")
    subprocess.run([java, os.path.join(HERE, "ImageShrink.java"), img_raw, os.path.join(assets, "exercises"), "480", "0.70"],
                   check=True)
    print(f"{len(entries)} ejercicios")


def parse_body(ts_text):
    """Extrae {slug: [paths]} de bodyFront.ts / bodyBack.ts."""
    parts = {}
    for block in re.split(r"\n\s*\{\s*\n\s*slug:", ts_text)[1:]:
        slug = re.match(r'\s*"([a-z-]+)"', block).group(1)
        paths = re.findall(r'"(M[^"]+)"', block)
        parts.setdefault(slug, []).extend(paths)
    return parts


def build_anatomy(work, assets):
    body = os.path.join(work, "body")
    wrapper = open(os.path.join(body, "SvgMaleWrapper.tsx"), encoding="utf-8").read()
    outlines = re.findall(r'd="(M [^"]+)"', wrapper)
    data = {
        "front": {"viewBox": [0, 0, 724, 1448], "outline": outlines[0],
                  "parts": parse_body(open(os.path.join(body, "bodyFront.ts"), encoding="utf-8").read())},
        "back": {"viewBox": [724, 0, 724, 1448], "outline": outlines[1],
                 "parts": parse_body(open(os.path.join(body, "bodyBack.ts"), encoding="utf-8").read())},
    }
    out_dir = os.path.join(assets, "catalog")
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, "anatomy.json"), "w", encoding="utf-8") as f:
        json.dump(data, f, separators=(",", ":"))
    print("anatomía:", {k: len(v["parts"]) for k, v in data.items()})


if __name__ == "__main__":
    work_dir, assets_dir = sys.argv[1], sys.argv[2]
    # El mapa anatómico solo se regenera si están las fuentes de react-native-body-highlighter.
    if os.path.isdir(os.path.join(work_dir, "body")):
        build_anatomy(work_dir, assets_dir)
    build_catalog(work_dir, assets_dir)
