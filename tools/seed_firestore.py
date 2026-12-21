#!/usr/bin/env python3
"""Fase 1 do banco (docs/banco-de-dados.md): carrega no Firestore `geral` os bancos globais e o plano atual.

Uso:  python3 tools/seed_firestore.py            # só mostra o que gravaria (dry-run)
      python3 tools/seed_firestore.py --gravar   # grava no Firestore
Usa ids fixos e SOBRESCREVE os campos que grava (edições feitas direto no banco nesses campos se perdem).
Preserva os vínculos com contas (`treinadores.uid` e `planos.alunoId`) e campos que o script não conhece.
O acesso vem do `gcloud auth` (conta do Tiago); não guarda credenciais.
"""
import json, re, subprocess, sys, unicodedata, urllib.request
from pathlib import Path

PROJETO, BANCO = "myfit-cb1dc", "geral"
CONTA = "tiagobrasilll@gmail.com"
RAIZ = Path(__file__).resolve().parent.parent
BASE = f"projects/{PROJETO}/databases/{BANCO}/documents"
TREINADOR = "gabriel"


def slug(t):
    t = unicodedata.normalize("NFD", t).encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9]+", "-", t).strip("-")


def valor(v):
    if v is None: return {"nullValue": None}
    if isinstance(v, bool): return {"booleanValue": v}
    if isinstance(v, int): return {"integerValue": str(v)}
    if isinstance(v, float): return {"doubleValue": v}
    if isinstance(v, str): return {"stringValue": v}
    if isinstance(v, list): return {"arrayValue": {"values": [valor(x) for x in v]}}
    if isinstance(v, dict): return {"mapValue": {"fields": {k: valor(x) for k, x in v.items()}}}
    raise TypeError(type(v))


def doc(caminho, campos):
    return {"update": {"name": f"{BASE}/{caminho}", "fields": {k: valor(v) for k, v in campos.items()}},
            "updateMask": {"fieldPaths": list(campos)}}


def montar():
    plano = json.loads((RAIZ / "app/src/main/assets/plano.json").read_text())
    docs = []
    docs.append(doc(f"treinadores/{TREINADOR}", {"nome": plano["treinador"], "cref": plano["cref"]}))

    tipos = {"PUSH": "Push", "PULL": "Pull", "LEGS": "Legs", "LEGS & PULL": "Legs & Pull"}
    def tipo_de(nome):
        base = re.sub(r"\s+[A-Z]$", "", nome.strip())
        return slug(tipos.get(base, base.title())), tipos.get(base, base.title())
    for t in plano["treinos"]:
        tid, tnome = tipo_de(t["nome"])
        docs.append(doc(f"tiposTreino/{tid}", {"nome": tnome, "descricao": "", "treinadorId": TREINADOR}))

    exercicios, tecnicas = {}, {}
    for t in plano["treinos"]:
        for e in t["exercicios"]:
            eid = slug(e["nome"])
            x = exercicios.setdefault(eid, {"nome": e["nome"], "grupo": e["grupo"], "carga": e["carga"], "videos": []})
            for v in e["videos"]:
                if v not in x["videos"]: x["videos"].append(v)
            if e.get("tecnica"):
                tid = slug(e["tecnica"])
                x2 = tecnicas.setdefault(tid, {"nome": e["tecnica"], "videos": []})
                for v in e.get("tecnicaVideos", []):
                    if v not in x2["videos"]: x2["videos"].append(v)
    for eid, x in exercicios.items():
        tipo = "preparo" if x["grupo"] in ("Alongamento", "Mobilidade", "Abdome") else ("carga" if x["carga"] else "tempo")
        docs.append(doc(f"exercicios/{eid}", {"nome": x["nome"], "grupo": x["grupo"], "tipo": tipo, "aliases": [], "ativo": True, "treinadorId": TREINADOR, "videos": x["videos"]}))
        for i, v in enumerate(x["videos"]):
            docs.append(doc(f"exercicios/{eid}/videos/{v}", {"youtubeId": v, "titulo": x["nome"], "origem": "oficial", "donoId": TREINADOR,
                                                              "visibilidade": "plataforma", "ordem": i}))
    for tid, x in tecnicas.items():
        docs.append(doc(f"tecnicas/{tid}", {"nome": x["nome"], "descricao": "", "ativo": True, "treinadorId": TREINADOR, "videos": x["videos"]}))
        for i, v in enumerate(x["videos"]):
            docs.append(doc(f"tecnicas/{tid}/videos/{v}", {"youtubeId": v, "titulo": x["nome"], "origem": "oficial", "donoId": TREINADOR,
                                                            "visibilidade": "plataforma", "ordem": i}))

    pid = "treino-12-tiago"
    docs.append(doc(f"planos/{pid}", {
        "treinadorId": TREINADOR, "nome": "Treino 12", "vigencia": "12 semanas",
        "observacoesGerais": plano["observacoesGerais"], "planejamento": plano["planejamento"],
        "microciclos": [{"n": m["n"], "meta": m["meta"], "pctMin": float(m["pctMin"]), "pctMax": float(m["pctMax"]), "aviso": m["aviso"]} for m in plano["microciclos"]],
    }))
    for t in plano["treinos"]:
        tid, _ = tipo_de(t["nome"])
        itens = []
        for i, e in enumerate(t["exercicios"]):
            itens.append({"ordem": i, "exercicioId": slug(e["nome"]), "series": e["series"], "tempo": e.get("tempo"), "descanso": e["descanso"],
                          "tecnicaId": slug(e["tecnica"]) if e.get("tecnica") else None, "notas": e["notas"], "carga": e["carga"]})
        docs.append(doc(f"planos/{pid}/treinos/{t['letra']}", {"letra": t["letra"], "nome": t["nome"], "tipoTreinoId": tid, "nota": t["nota"], "itens": itens}))
    unicos = {}
    for d in docs: unicos[d["update"]["name"]] = d  # sem escrita duplicada no mesmo lote
    return list(unicos.values())


def token():
    return subprocess.run(["gcloud", "auth", "print-access-token", f"--account={CONTA}"], capture_output=True, text=True, check=True).stdout.strip()


def gravar(docs):
    tk = token()
    for i in range(0, len(docs), 200):
        lote = docs[i:i + 200]
        req = urllib.request.Request(
            f"https://firestore.googleapis.com/v1/projects/{PROJETO}/databases/{BANCO}/documents:commit",
            data=json.dumps({"writes": lote}).encode(), method="POST",
            headers={"Authorization": f"Bearer {tk}", "x-goog-user-project": PROJETO, "Content-Type": "application/json"})
        with urllib.request.urlopen(req) as r:
            print(f"lote {i // 200 + 1}: {len(json.loads(r.read())['writeResults'])} documentos gravados")


if __name__ == "__main__":
    docs = montar()
    cont = {}
    for d in docs:
        c = d["update"]["name"].split("/documents/")[1].split("/")
        k = "/".join(c[i] for i in range(0, len(c), 2))
        cont[k] = cont.get(k, 0) + 1
    for k, n in sorted(cont.items()): print(f"{n:4d}  {k}")
    print("total:", len(docs))
    if "--gravar" in sys.argv: gravar(docs)
    else: print("(dry-run: nada foi gravado; use --gravar)")
