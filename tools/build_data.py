#!/usr/bin/env python3
"""Gera os JSON de assets do app a partir do PDF atual, dos shorts do canal e dos treinos antigos.

Uso: python3 -I tools/build_data.py PDF.pdf shorts.txt DIR_ZIPS_EXTRAIDOS app/src/main/assets
"""
import json, re, subprocess, sys, unicodedata
from pathlib import Path


def norm(s):
    s = unicodedata.normalize("NFD", s.lower())
    s = "".join(c for c in s if unicodedata.category(c) != "Mn")
    s = re.sub(r"[^a-z0-9 ]+", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def pdf_uris(pdf):
    d = Path(pdf).read_bytes()
    return [u.decode() for u in re.findall(rb"/URI\s*\(([^)]*)\)", d)]


def yt_id(url):
    m = re.search(r"[?&]v=([\w-]{11})", url) or re.search(r"youtu\.be/([\w-]{11})", url) or re.search(r"shorts/([\w-]{11})", url)
    return m.group(1) if m else None


NO_LOAD_GROUPS = {"alongamento"}


def parse_series(raw):
    out = []
    for tok in [t.strip() for t in raw.split(",") if t.strip()]:
        m = re.fullmatch(r"(\d+)\s*[xX]\s*(.+)", tok)
        if m:
            out += [m.group(2).strip()] * int(m.group(1))
        else:
            out.append(tok)
    return out


def parse_plan(pdf, uris):
    txt = subprocess.run(["pdftotext", "-layout", pdf, "-"], capture_output=True, text=True, check=True).stdout
    lines = [l.strip() for l in txt.splitlines() if l.strip()]
    plan = {"treinador": "Gabriel Cardoso Camargo", "cref": "CREF 046325-G PR", "treinos": [], "observacoesGerais": []}
    # cabeçalho
    i = next(k for k, l in enumerate(lines) if l.startswith("Observações Gerais"))
    j = next(k for k, l in enumerate(lines) if l.startswith("PLANEJAMENTO PARA"))
    plan["observacoesGerais"] = [re.sub(r"^-\s*", "", l) for l in lines[i + 1:j]]
    plan["planejamento"] = " ".join(lines[j:j + 3])
    k = next(n for n, l in enumerate(lines) if re.fullmatch(r"Treino [A-E]", l))
    lines = lines[k:]

    vid = 0
    cur = None  # treino
    ex = None
    n = 0
    while n < len(lines):
        l = lines[n]
        m = re.fullmatch(r"Treino ([A-E])", l)
        if m:
            cur = {"letra": m.group(1), "nome": "", "nota": [], "exercicios": []}
            plan["treinos"].append(cur)
            # próximas: letra, "N exercícios", nome
            n += 1
            while n < len(lines) and not (len(lines[n]) > 3 and not re.fullmatch(r"[A-E]|\d+ exercícios.*|[A-E]\s+\d+ exercícios", lines[n])):
                n += 1
            cur["nome"] = lines[n].title().replace("Push", "Push").replace("Legs", "Legs")
            cur["nome"] = lines[n]
            ex = None
            n += 1
            continue
        if re.fullmatch(r"[A-E]\s+\d+ exercícios", l) or re.fullmatch(r"\d+", l):
            n += 1
            continue
        if l.endswith("vídeo") and l != "vídeo":
            name = l[: -len("vídeo")].strip()
            url = uris[vid]; vid += 1
            # número, grupo, séries, descanso
            n += 1
            if re.fullmatch(r"\d+", lines[n]): n += 1
            grupo = lines[n]; n += 1
            ser = lines[n]; assert ser.startswith("Séries:"), (name, ser); n += 1
            desc = lines[n]; assert desc.startswith("Descanso:"), (name, desc); n += 1
            raw = ser.split(":", 1)[1].strip()
            time_based = bool(re.search(r"seg|min", raw, re.I)) or "O" in raw.split("S")[0][-1:] and "SEG" in raw.upper()
            ex = {
                "nome": name.title() if name.isupper() else name,
                "grupo": grupo,
                "seriesRaw": raw,
                "series": [] if time_based else parse_series(raw),
                "tempo": raw if time_based else None,
                "descanso": desc.split(":", 1)[1].strip(),
                "videoPdf": yt_id(url),
                "tecnica": None, "tecnicaVideo": None, "notas": [],
                "carga": (norm(grupo) not in NO_LOAD_GROUPS) and not time_based,
            }
            cur["exercicios"].append(ex)
            continue
        if l == "vídeo":
            url = uris[vid]; vid += 1
            n += 1
            if n < len(lines) and lines[n].startswith("Técnica:"):
                ex["tecnica"] = lines[n].split(":", 1)[1].strip()
                ex["tecnicaVideo"] = yt_id(url)
                n += 1
            continue
        # nota solta
        (ex["notas"] if ex else cur["nota"]).append(l)
        n += 1
    assert vid == len(uris), (vid, len(uris))
    return plan


def parse_microciclos(zips, semanas=12):
    """Metas por microciclo do PDF de mesociclo do treinador (6 semanas); repete para completar as 12 semanas do plano atual."""
    pdf = next(Path(zips).glob("t11/*/*.pdf"))
    txt = subprocess.run(["pdftotext", "-layout", str(pdf), "-"], capture_output=True, text=True, check=True).stdout
    base = []
    for l in txt.splitlines():
        m = re.match(r"\s*MICROCI\w+\s+(\d)\s{3,}(.+)", l)
        if m and len(base) < 6:
            meta = re.sub(r"\s+", " ", m.group(2)).strip()
            pct = re.search(r"(\d+)\s*à\s*(\d+)%", meta)
            aviso = "Envie fotos e relatório ao Gabriel para ajustar a próxima planilha." if "RENOVA" in meta.upper() else None
            meta = re.sub(r"\s*ENVIAR FOTOS.*$", "", meta).strip()
            base.append({"meta": meta, "pctMin": float(pct.group(1)) if pct else 0.0, "pctMax": float(pct.group(2)) if pct else 0.0, "aviso": aviso})
    assert len(base) == 6, base
    return [dict(base[(n - 1) % 6], n=n) for n in range(1, semanas + 1)]


def build_videos(shorts_txt):
    """título normalizado -> ids, do mais novo para o mais antigo (ordem do canal)."""
    vids = {}
    titles = {}
    for line in Path(shorts_txt).read_text().splitlines():
        if "|" not in line: continue
        i, t = line.split("|", 1)
        vids.setdefault(norm(t), []).append(i)
        titles.setdefault(norm(t), t)
    return vids, titles


def best_video(name, vids):
    k = norm(name)
    if k in vids: return vids[k]
    # tolerância: plural simples e sem "com"/"na"
    alt = {k.rstrip("s"), re.sub(r"\b(na|no|com|de|da|do)\b ", "", k)}
    for key, ids in vids.items():
        kk = re.sub(r"\b(na|no|com|de|da|do)\b ", "", key)
        if kk in alt or key.rstrip("s") in alt: return ids
    return []


def parse_history(root):
    """Cargas dos blocos antigos: {nome_normalizado: [{bloco, micro, data, cargas[], obs}]} (cronológico)."""
    hist = {}
    for bloco in sorted(Path(root).glob("t*"), key=lambda p: int(p.name[1:])):
        num = int(bloco.name[1:])
        micro_files = sorted(bloco.rglob("Microciclo *.md"), key=lambda p: int(re.search(r"Microciclo (\d+)", p.name).group(1)))
        for f in micro_files:
            micro = int(re.search(r"Microciclo (\d+)", f.name).group(1))
            data = None
            for line in f.read_text(errors="ignore").splitlines():
                m = re.match(r"##\s*Data\s*-?\s*(\S+)", line)
                if m: data = m.group(1); continue
                if not line.startswith("|") or "Exercício" in line or "---" in line: continue
                cells = [c.strip() for c in line.strip().strip("|").split("|")]
                if len(cells) < 4: continue
                name = cells[1]
                if not name: continue
                cargas = []
                for c in cells[2:]:
                    mm = re.fullmatch(r"(\d+(?:[.,]\d+)?)\s*(?:kg|kk|kgl)?", c, re.I)
                    if mm and "-" not in c: cargas.append(float(mm.group(1).replace(",", ".")))
                if cargas:
                    hist.setdefault(norm(name), []).append({"bloco": num, "micro": micro, "data": data, "cargas": cargas, "nome": name})
    return hist


# ---- revisão de português (o PDF vem em caixa alta, com acentos perdidos e erros de digitação) ----
NOTAS = {
    "OS DROPS SERÃO APENAS NA ÚLTIMA SÉRIE": "Os drops serão apenas na última série.",
    "TIAGO, FAÇA COM A PEGADA PRONADA, DESLIZE O QUADRIL MAIS Â FRENTE. SIM, DEPOIS DA ELEVAÇÃO": "Tiago, faça com a pegada pronada e deslize o quadril mais à frente. Sim, depois da elevação.",
    "TIAGO, SE NECESSÁRIO. MANTENHA AS SÉRIES PREPARATÓRIAS.": "Tiago, se necessário, mantenha as séries preparatórias.",
    "TIAGO, FAÇA NO BANCO DECLINADO": "Tiago, faça no banco declinado.",
    "USE A REDUÇÃO DE CARGA DO DROP PRA FAZER COM MÁXIMA TÉCNICA": "Use a redução de carga do drop para fazer com máxima técnica.",
    "UNILATERAL": "Unilateral.",
    "FAÇÃ ANTES DO V-SQUAT POR FAVOR": "Faça antes do V-Squat, por favor.",
    "PRIMEIRA SÉRIE LEVE": "Primeira série leve.",
    "TIAGO, FAÇA N SENTIDO ONTÁRIO AO QUE EU EXPLICO. COMECE CM 7 REPS E TERMINE CM 3 REPS, DESCANSANDO 5SEG": "Tiago, faça no sentido contrário ao que eu explico. Comece com 7 repetições e termine com 3, descansando 5 s entre os blocos.",
    "ENTRE OS BLOCOS": None,
    "TIAGO, FAÇA UNILATERAL AS SÉRIES NORMAIS. E, MUSCLE ROUND FAÇA BILATERAL": "Tiago, faça as séries normais unilaterais e o Muscle Round bilateral.",
    "TIAGO, SE DER TEMPO ME AVISE QUE INCLUIMOS PANTURRILHA NESSE TREINO": "Tiago, se der tempo, me avise para incluirmos panturrilha nesse treino.",
    "TIAGO, A=NA ÚLTIMA SÉRIE FAÇA ALTERNADO APÓS FALHAR": "Tiago, na última série, faça alternado após falhar.",
    "TIAGO, FAÇA UM REST DE 20 SEGUNDOS": "Tiago, faça um rest de 20 segundos.",
    "Use a Máquina de cabo com a mesma pegada": "Use a máquina de cabo com a mesma pegada.",
}
TECNICAS = {"BACK OFF SET": "Back off set", "MUSCLE ROUND": "Muscle round", "DROP SET": "Drop set", "MÉTODO 3/7": "Método 3/7"}
GERAIS = [
    "Ajuste o peso para a quantidade de repetições estipulada em cada série.",
    "É obrigatória a realização dos exercícios de flexibilidade e mobilidade.",
    "Faça uma série de aquecimento, se necessário, com cerca de 5 a 6 repetições antes da falha. Na penúltima série, chegue bem próximo à falha, com cerca de 1 a 2 repetições, e na última série busque a falha máxima.",
    "Falha = falha técnica. Perdeu o padrão de movimento, não adianta insistir.",
    "180 min de aeróbico por semana, entre 130 e 140 bpm (fracione da maneira que for mais conveniente).",
    "Cadência: 2/0/3/0 (excêntrica controlada, concêntrica mais forte). Evite força elástica na transição.",
]
PLANEJAMENTO = "Planejamento para 12 semanas: Tiago, para você manteremos a progressão de carga de acordo com o alcance da faixa de repetições e a melhora do padrão de movimento. Mas relate sempre."
METAS = {
    "Calibragem de carga, adaptação ao treino.": "Calibragem de carga e adaptação ao treino.",
    "Manter carga, tentar chegar nos limiares máximos das faixas de repetições de cada exercício.": "Manter a carga e tentar chegar aos limites máximos das faixas de repetições de cada exercício.",
    "Manter carga e repetições, melhorar técnica do exercício e controle da carga.": "Manter carga e repetições; melhorar a técnica do exercício e o controle da carga.",
    "Progredir carga em 5 à 10%, reduzir 2 à 3 repetições.": "Progredir a carga em 5 a 10% e reduzir 2 a 3 repetições.",
}

def corrige_nome(n):
    n = re.sub(r"\b(De|Do|Da|Com|Na|No|Em)\b(?!$)", lambda m: m.group(1).lower(), n)
    n = n.replace("Maquina", "Máquina")
    return n[0].upper() + n[1:]

def corrige_tempo(t):
    if not t: return t
    t = re.sub(r"(?<=\d)[Oo]", "0", t.strip())
    t = re.sub(r"^(\d+)\s*X\s*(\d+)\s*SEG$", r"\1 × \2 s", t, flags=re.I)
    t = re.sub(r"^(\d+)\s*SEG$", r"\1 s", t, flags=re.I)
    t = re.sub(r"^(\d+)\s*MIN$", r"\1 min", t, flags=re.I)
    return t

SERIES_ESPECIAIS = {"BACK OFF SET": "Back off", "MUSCLE ROUND": "Muscle round", "MUSCKE ROUND": "Muscle round", "8-12+DROP": "8-12 + drop",
                    "8-12+REST PAUSE": "8-12 + rest-pause", "3/7": "Método 3/7"}

def corrige_serie(x):
    if x.strip() in SERIES_ESPECIAIS: return SERIES_ESPECIAIS[x.strip()]
    x = x.replace("(EVE)", "(LEVE)")
    return re.sub(r"\s*\(LEVE\)", " (leve)", x)

def corrige_plano(plan):
    plan["observacoesGerais"] = GERAIS
    plan["planejamento"] = PLANEJAMENTO
    for t in plan["treinos"]:
        t["nota"] = [NOTAS.get(n, n) for n in t.get("nota", []) if NOTAS.get(n, n)]
        for e in t["exercicios"]:
            e["nome"] = corrige_nome(e["nome"])
            e["tempo"] = corrige_tempo(e.get("tempo"))
            e["series"] = [corrige_serie(x) for x in e["series"]]
            if e.get("tecnica"): e["tecnica"] = TECNICAS.get(e["tecnica"], e["tecnica"])
            if e.get("descanso") == "AUTOSUGERIDO": e["descanso"] = "Autosugerido"
            e["notas"] = [NOTAS.get(n, n) for n in e.get("notas", []) if NOTAS.get(n, n)]
    for m in plan["microciclos"]:
        m["meta"] = METAS.get(m["meta"], m["meta"])

def main():
    pdf, shorts, zips, out = sys.argv[1:5]
    uris = pdf_uris(pdf)
    plan = parse_plan(pdf, uris)
    vids, titles = build_videos(shorts)
    miss = 0
    for t in plan["treinos"]:
        for e in t["exercicios"]:
            ids = best_video(e["nome"], vids)
            pdf_id = e["videoPdf"]
            if ids:
                e["videos"] = ids + ([pdf_id] if pdf_id and pdf_id not in ids else [])
                e["origemVideo"] = "canal"
            else:
                e["videos"] = [pdf_id] if pdf_id else []
                e["origemVideo"] = "pdf"
                miss += 1
            if e["tecnicaVideo"]:
                e["tecnicaVideos"] = [e["tecnicaVideo"]]
    plan["microciclos"] = parse_microciclos(zips)
    corrige_plano(plan)
    hist = parse_history(zips)
    outp = Path(out); outp.mkdir(parents=True, exist_ok=True)
    (outp / "plano.json").write_text(json.dumps(plan, ensure_ascii=False, indent=1))
    (outp / "historico.json").write_text(json.dumps(hist, ensure_ascii=False))
    tot = sum(len(t["exercicios"]) for t in plan["treinos"])
    matched = sum(1 for t in plan["treinos"] for e in t["exercicios"] if norm(e["nome"]) in hist)
    print(f"treinos={len(plan['treinos'])} exercicios={tot} sem_video_no_canal={miss} com_historico={matched} nomes_historico={len(hist)}")


if __name__ == "__main__":
    main()
