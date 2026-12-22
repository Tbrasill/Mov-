"""Verifica as pré-condições do perfil pessoal sem imprimir dados dos usuários."""
import json
import urllib.request

from seed_firestore import BASE, CONTA, PROJETO, token


def main():
    headers = {"Authorization": "Bearer " + token(), "x-goog-user-project": PROJETO}

    def ler(caminho):
        req = urllib.request.Request(
            f"https://firestore.googleapis.com/v1/{BASE}/{caminho}", headers=headers
        )
        with urllib.request.urlopen(req, timeout=20) as resposta:
            return json.load(resposta)["fields"]

    plano = ler("planos/treino-12-tiago?mask.fieldPaths=alunoId")
    uid = plano.get("alunoId", {}).get("stringValue")
    if not uid or "/" in uid:
        raise SystemExit("Plano sem UID válido")
    campos = ["ativo", "email", "planoId", "papel"]
    mascara = "&".join("mask.fieldPaths=" + campo for campo in campos)
    perfil = ler(f"usuarios/{uid}?{mascara}")
    if perfil.get("email", {}).get("stringValue") != CONTA:
        raise SystemExit("Dono do plano não confirmado")
    if perfil.get("ativo", {}).get("booleanValue", True) is not True:
        raise SystemExit("Perfil desativado")
    if perfil.get("planoId", {}).get("stringValue") != "treino-12-tiago":
        raise SystemExit("Vínculo de plano divergente")
    if perfil.get("papel", {}).get("stringValue") not in ("aluno", "admin"):
        raise SystemExit("Papel pessoal não confirmado")
    print("Perfil ativo e vínculo recíproco confirmados")
    versao = ler("app/versao?mask.fieldPaths=versionCode")
    print("Versão atual", int(versao["versionCode"]["integerValue"]))


if __name__ == "__main__":
    main()
