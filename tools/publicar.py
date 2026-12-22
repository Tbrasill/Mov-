#!/usr/bin/env python3
"""Publica a release no Firestore `geral`; o app mostra a tela de atualização obrigatória.

Antes: aumente versionCode em app/build.gradle.kts.
Uso:  python3 tools/publicar.py
Compila, confere/publica as regras, envia o APK em partes e só então anuncia a versão.
O acesso vem do `gcloud auth`, como em seed_firestore.py.
"""
import base64, glob, hashlib, json, os, subprocess, sys, urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from seed_firestore import PROJETO, BANCO, BASE, RAIZ, token, valor

API = "https://firestore.googleapis.com/v1/"
REGRAS = "https://firebaserules.googleapis.com/v1/"
PARTE = 900_000


def pedir(tk, url, metodo="GET", corpo=None):
    req = urllib.request.Request(url, data=json.dumps(corpo).encode() if corpo else None, method=metodo,
                                 headers={"Authorization": f"Bearer {tk}", "x-goog-user-project": PROJETO, "Content-Type": "application/json"})
    with urllib.request.urlopen(req) as r:
        return json.loads(r.read() or b"{}")


def compilar():
    javac = sorted(glob.glob(os.path.expanduser("~/.gradle/jdks/*17*/**/bin/javac"), recursive=True))
    env = dict(os.environ, **({"JAVA_HOME": str(Path(javac[0]).parents[1])} if javac else {}))
    subprocess.run(["./gradlew", "assembleRelease", "-q"], cwd=RAIZ, env=env, check=True)
    pasta = RAIZ / "app/build/outputs/apk/release"
    info = json.loads((pasta / "output-metadata.json").read_text())["elements"][0]
    return (pasta / info["outputFile"]).read_bytes(), info["versionCode"], info["versionName"]


def publicar_regras(tk):
    release = f"projects/{PROJETO}/releases/cloud.firestore/{BANCO}"
    atual = pedir(tk, REGRAS + pedir(tk, REGRAS + release)["rulesetName"])["source"]["files"][0]["content"]
    nova = (RAIZ / "firestore.rules").read_text()
    if atual.strip() == nova.strip():
        return
    anterior = subprocess.run(["git", "show", "HEAD:firestore.rules"], cwd=RAIZ, capture_output=True, text=True, check=True).stdout
    if atual.strip() != anterior.strip():
        sys.exit("As regras publicadas são diferentes das do repositório. Nada foi alterado.")
    conjunto = pedir(tk, REGRAS + f"projects/{PROJETO}/rulesets", "POST",
                     {"source": {"files": [{"name": "firestore.rules", "content": nova}]}})["name"]
    pedir(tk, REGRAS + release, "PATCH", {"release": {"name": release, "rulesetName": conjunto}})
    print("regras publicadas")


def main():
    apk, codigo, nome = compilar()
    tk = token()
    try:
        no_ar = int(pedir(tk, f"{API}{BASE}/app/versao")["fields"]["versionCode"]["integerValue"])
    except urllib.error.HTTPError as e:
        if e.code != 404: raise
        no_ar = 0
    if codigo <= no_ar:
        sys.exit(f"Já existe a versão {no_ar} publicada: aumente o versionCode.")
    publicar_regras(tk)
    partes = [apk[i:i + PARTE] for i in range(0, len(apk), PARTE)]
    for i, p in enumerate(partes):
        pedir(tk, f"{API}{BASE}/app/versao/partes/{codigo}-{i}", "PATCH",
              {"fields": {"dados": {"bytesValue": base64.b64encode(p).decode()}}})
        print(f"\renviando {i + 1}/{len(partes)}", end="", flush=True)
    campos = {"versionCode": codigo, "versionName": nome, "partes": len(partes), "sha256": hashlib.sha256(apk).hexdigest()}
    pedir(tk, f"{API}{BASE}/app/versao", "PATCH", {"fields": {k: valor(v) for k, v in campos.items()}})
    # Apaga as partes de versões antigas.
    pagina = ""
    while True:
        r = pedir(tk, f"{API}{BASE}/app/versao/partes?mask.fieldPaths=__name__&pageSize=100{pagina}")
        for d in r.get("documents", []):
            if not d["name"].rsplit("/", 1)[1].startswith(f"{codigo}-"):
                pedir(tk, API + d["name"], "DELETE")
        if "nextPageToken" not in r: break
        pagina = "&pageToken=" + r["nextPageToken"]
    print(f"\nversão {nome} ({codigo}) publicada")


if __name__ == "__main__":
    main()
