#!/usr/bin/env python3
"""Publicação interna do Movê. Execute com --help para os modos de verificação e recuperação."""
import argparse
import base64
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
import urllib.error
import urllib.parse
import urllib.request
from contextlib import contextmanager
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from seed_firestore import PROJETO, BANCO, BASE, RAIZ, token, valor

API = "https://firestore.googleapis.com/v1/"
REGRAS = "https://firebaserules.googleapis.com/v1/"
RELEASE = f"projects/{PROJETO}/releases/cloud.firestore/{BANCO}"
ATIVA = f"{BASE}/app/versao"
HISTORICO = f"{BASE}/publicacoes"
TRAVA = f"{BASE}/operacoes/publicacao"
PARTE = 900_000
MAX_PARTES = 256


def pedir(tk, url, metodo="GET", corpo=None):
    req = urllib.request.Request(url, data=json.dumps(corpo).encode() if corpo else None, method=metodo,
                                 headers={"Authorization": f"Bearer {tk}", "x-goog-user-project": PROJETO,
                                          "Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.loads(r.read() or b"{}")


def ler(tk, caminho):
    try:
        return pedir(tk, API + caminho)
    except urllib.error.HTTPError as erro:
        if erro.code != 404:
            raise
        return None


def git(*args):
    return subprocess.check_output(["git", *args], cwd=RAIZ, text=True).strip()


def ambiente():
    env = os.environ.copy()
    jdks = sorted(Path.home().glob(".gradle/jdks/*17*/**/bin/javac"))
    if jdks:
        env.setdefault("JAVA_HOME", str(jdks[0].parents[1]))
    return env


def verificar_apk(apk):
    sdk = Path(os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT") or Path.home() / "Library/Android/sdk")
    pastas = [p for p in (sdk / "build-tools").iterdir() if re.fullmatch(r"\d+\.\d+\.\d+", p.name)]
    ferramentas = max(pastas, key=lambda p: tuple(map(int, p.name.split("."))))
    esperado = (RAIZ / "config/apk-cert.sha256").read_text().strip()
    with tempfile.TemporaryDirectory() as tmp:
        arquivo = Path(tmp) / "validar.apk"
        arquivo.write_bytes(apk)
        assinatura = subprocess.check_output(
            [ferramentas / "apksigner", "verify", "--print-certs", arquivo], env=ambiente(), text=True)
        certificados = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-f0-9]{64})$", assinatura, re.M)
        if certificados != [esperado]:
            raise SystemExit("O certificado do APK diverge do certificado interno do Movê.")
        dados = subprocess.check_output([ferramentas / "aapt", "dump", "badging", arquivo], text=True)
    pacote = re.search(r"^package: name='br\.com\.tiago\.treino' versionCode='(\d+)' versionName='([^']+)'", dados)
    if not pacote or "application-debuggable" in dados.splitlines():
        raise SystemExit("O APK precisa ser uma release do Movê.")
    return int(pacote[1]), pacote[2]


def compilar():
    subprocess.run(["./gradlew", ":app:assembleRelease", "-q"], cwd=RAIZ, env=ambiente(), check=True)
    pasta = RAIZ / "app/build/outputs/apk/release"
    info, = json.loads((pasta / "output-metadata.json").read_text())["elements"]
    apk = (pasta / info["outputFile"]).read_bytes()
    codigo, nome = verificar_apk(apk)
    if (codigo, nome) != (info["versionCode"], info["versionName"]):
        raise SystemExit("A versão do APK diverge da saída do Gradle.")
    quantidade = (len(apk) + PARTE - 1) // PARTE
    if not 1 <= quantidade <= MAX_PARTES:
        raise SystemExit("Tamanho incompatível com o atualizador.")
    campos = {"versionCode": codigo, "versionName": nome, "partes": quantidade,
              "sha256": hashlib.sha256(apk).hexdigest()}
    print(f"APK verificado: {nome} ({codigo}), SHA-256 {campos['sha256']}")
    return apk, {k: valor(v) for k, v in campos.items()}


def regras_ativas(tk):
    conjunto = pedir(tk, REGRAS + RELEASE)["rulesetName"]
    arquivo, = pedir(tk, REGRAS + conjunto)["source"]["files"]
    return conjunto, arquivo["content"].strip()


def publicar_regras(tk, base):
    atual, conteudo = regras_ativas(tk)
    nova = (RAIZ / "firestore.rules").read_text().strip()
    if conteudo == nova:
        return atual
    if not base or not re.fullmatch("[0-9a-f]{7,40}", base) or conteudo != git("show", f"{base}:firestore.rules"):
        raise SystemExit("Indique em --base-regras o SHA da versão efetivamente publicada.")
    conjunto = pedir(tk, REGRAS + f"projects/{PROJETO}/rulesets", "POST",
                     {"source": {"files": [{"name": "firestore.rules", "content": nova}]}})["name"]
    if regras_ativas(tk)[0] != atual:
        raise SystemExit("As regras mudaram durante a preparação.")
    print(f"Alterando regras de {atual} para {conjunto}.")
    pedir(tk, REGRAS + RELEASE, "PATCH", {"release": {"name": RELEASE, "rulesetName": conjunto}})
    if regras_ativas(tk) != (conjunto, nova):
        raise SystemExit("Confira a implantação das regras antes de anunciar o APK.")
    return conjunto


def codigo_de(campos):
    return int(campos["versionCode"]["integerValue"])


def baixar(tk, campos):
    codigo = codigo_de(campos)
    quantidade = int(campos["partes"]["integerValue"])
    if not 1 <= quantidade <= MAX_PARTES:
        raise SystemExit("Quantidade inválida de partes.")
    apk = bytearray()
    for indice in range(quantidade):
        parte = pedir(tk, f"{API}{ATIVA}/partes/{codigo}-{indice}")
        dados = base64.b64decode(parte["fields"]["dados"]["bytesValue"], validate=True)
        if not 1 <= len(dados) <= PARTE:
            raise SystemExit(f"Tamanho inválido na parte {indice}.")
        apk.extend(dados)
    if hashlib.sha256(apk).hexdigest() != campos["sha256"]["stringValue"]:
        raise SystemExit("O conteúdo remoto diverge do hash do APK.")
    return apk


def conferir(tk, campos):
    apk = baixar(tk, campos)
    if verificar_apk(apk) != (codigo_de(campos), campos["versionName"]["stringValue"]):
        raise SystemExit("O manifesto publicado diverge do APK.")
    return apk


@contextmanager
def exclusividade(tk, sha, retomar):
    # Depois de interrupção abrupta, a retomada exige confirmar o updateTime observado.
    trava = ler(tk, TRAVA)
    if trava and retomar != trava["updateTime"]:
        raise SystemExit(f"Publicação em curso. Confira o processo antes de retomar a trava {trava['updateTime']}.")
    condicao = {"currentDocument.updateTime": retomar} if retomar else {"currentDocument.exists": "false"}
    criada = pedir(tk, API + TRAVA + "?" + urllib.parse.urlencode(condicao), "PATCH",
                   {"fields": {"commit": valor(sha)}})
    try:
        yield criada["updateTime"]
    finally:
        restante = ler(tk, TRAVA)
        if restante and restante["updateTime"] == criada["updateTime"]:
            query = urllib.parse.urlencode({"currentDocument.updateTime": criada["updateTime"]})
            pedir(tk, API + TRAVA + "?" + query, "DELETE")


def promover(tk, campos, anterior, sha, regras, trava, regras_anteriores=None):
    codigo = codigo_de(campos)
    condicao = {"updateTime": anterior["updateTime"]} if anterior else {"exists": False}
    evento = dict(campos, commit=valor(sha), regras=valor(regras))
    if regras_anteriores:
        evento["regrasAnteriores"] = valor(regras_anteriores)
    if anterior:
        evento["anterior"] = valor(codigo_de(anterior["fields"]))
    escritas = [
        {"delete": TRAVA, "currentDocument": {"updateTime": trava}},
        {"update": {"name": ATIVA, "fields": campos}, "currentDocument": condicao},
        {"update": {"name": f"{HISTORICO}/{codigo}", "fields": evento},
         "currentDocument": {"exists": False},
         "updateTransforms": [{"fieldPath": "publicadoEm", "setToServerValue": "REQUEST_TIME"}]},
    ]
    if anterior:
        legado = f"{HISTORICO}/{codigo_de(anterior['fields'])}"
        if ler(tk, legado) is None:
            escritas.append({"update": {"name": legado, "fields": anterior["fields"]},
                             "currentDocument": {"exists": False}})
    pedir(tk, API + BASE + ":commit", "POST", {"writes": escritas})


def publicar(tk, apk, campos, sha, base, trava):
    anterior = ler(tk, ATIVA)
    codigo = codigo_de(campos)
    if anterior and codigo <= codigo_de(anterior["fields"]):
        raise SystemExit("O versionCode precisa superar a versão publicada. Use --conferir para validar.")
    if ler(tk, f"{HISTORICO}/{codigo}") is not None:
        raise SystemExit("Versão já arquivada. Escolha um novo versionCode.")
    for indice, inicio in enumerate(range(0, len(apk), PARTE)):
        dados = base64.b64encode(apk[inicio:inicio + PARTE]).decode()
        pedir(tk, f"{API}{ATIVA}/partes/{codigo}-{indice}", "PATCH", {"fields": {"dados": {"bytesValue": dados}}})
    baixar(tk, campos)
    regras_anteriores = regras_ativas(tk)[0]
    regras = publicar_regras(tk, base)
    promover(tk, campos, anterior, sha, regras, trava, regras_anteriores)
    if pedir(tk, API + ATIVA)["fields"] != campos or regras_ativas(tk)[0] != regras:
        raise SystemExit("Confira o manifesto e as regras publicados.")
    conferir(tk, campos)
    print(f"Versão {codigo} publicada e conferida. Commit {sha}.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modo = parser.add_mutually_exclusive_group()
    modo.add_argument("--validar", action="store_true", help="Compila e verifica o APK local.")
    modo.add_argument("--conferir", action="store_true", help="Confere APK ativo e regras contra o checkout.")
    modo.add_argument("--recuperar", type=int, help="Recupera APK histórico em app/build, sem alterar produção.")
    parser.add_argument("--base-regras", help="SHA Git da base publicada, exigido para mudar as regras.")
    parser.add_argument("--retomar-trava", help="updateTime da trava após confirmar encerramento do publicador anterior.")
    args = parser.parse_args()
    if args.recuperar is not None or args.conferir:
        tk = token()
        if args.conferir:
            campos = pedir(tk, API + ATIVA)["fields"]
            conferir(tk, campos)
            if regras_ativas(tk)[1] != (RAIZ / "firestore.rules").read_text().strip():
                raise SystemExit("As regras publicadas divergem da cópia local.")
            print(f"Versão ativa {codigo_de(campos)} e regras conferidas.")
        else:
            campos = pedir(tk, f"{API}{HISTORICO}/{args.recuperar}")["fields"]
            destino = RAIZ / f"app/build/recuperado-{args.recuperar}.apk"
            destino.parent.mkdir(exist_ok=True)
            destino.write_bytes(conferir(tk, campos))
            print(destino)
        return
    sha = git("rev-parse", "HEAD")
    apk, campos = compilar()
    if args.validar:
        return
    if git("status", "--porcelain") or git("rev-parse", "HEAD") != sha:
        raise SystemExit("Publique de um checkout limpo e estável.")
    remoto = git("ls-remote", "--exit-code", "origin", "refs/heads/production").split()[0]
    if remoto != sha:
        raise SystemExit("Publique somente o commit promovido em production.")
    tk = token()
    with exclusividade(tk, sha, args.retomar_trava) as trava:
        publicar(tk, apk, campos, sha, args.base_regras, trava)


if __name__ == "__main__":
    main()
