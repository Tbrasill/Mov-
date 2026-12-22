"""Operações administrativas de vínculo para perfis provisionados no Movê."""
import argparse
import hashlib
import re
import uuid


from publicar import API, BASE, git, pedir, token, valor


def preparar(tk, aluno, treinador, ativo, transacao):
    if aluno == treinador or not all(re.fullmatch(r"[A-Za-z0-9_-]{1,128}", uid)
                                     for uid in (aluno, treinador)):
        raise ValueError("Informe UIDs distintos e válidos.")
    chave = hashlib.sha256(f"{aluno}:{treinador}".encode()).hexdigest()
    caminho = f"{BASE}/vinculos/{chave}"
    perfis = [f"{BASE}/usuarios/{uid}" for uid in (aluno, treinador)]
    documentos = [caminho] + (perfis if ativo else [])
    respostas = pedir(tk, API + BASE + ":batchGet", "POST", {
        "transaction": transacao, "documents": documentos,
        "mask": {"fieldPaths": ["ativo", "papel", "alunoUid", "treinadorUid"]},
    })
    existentes = {r["found"]["name"]: r["found"]["fields"] for r in respostas if "found" in r}
    anterior = existentes.get(caminho)
    if anterior:
        dados = anterior
        if dados["alunoUid"] != valor(aluno) or dados["treinadorUid"] != valor(treinador):
            raise ValueError("Participantes divergentes.")
        if dados["ativo"] == valor(ativo):
            return []
    elif not ativo:
        return []

    if ativo:
        for nome, papel in zip(perfis, ("aluno", "treinador")):
            campos = existentes.get(nome, {})
            if campos.get("papel") != valor(papel) or campos.get("ativo", valor(True)) != valor(True):
                raise ValueError("Perfil ausente, inativo ou com papel incompatível.")

    campos = {"ativo": valor(ativo), "alunoUid": valor(aluno), "treinadorUid": valor(treinador)}
    condicao = {"exists": anterior is not None}
    evento = {"vinculo": valor(chave), "ativo": valor(ativo), "commit": valor(git("rev-parse", "HEAD"))}
    return [
        {"update": {"name": caminho, "fields": campos}, "currentDocument": condicao},
        {"update": {"name": f"{BASE}/auditoria/{uuid.uuid4().hex}", "fields": evento},
         "currentDocument": {"exists": False},
         "updateTransforms": [{"fieldPath": "quando", "setToServerValue": "REQUEST_TIME"}]},
    ]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("acao", choices=["vincular", "revogar"])
    parser.add_argument("--aluno", required=True)
    parser.add_argument("--treinador", required=True)
    parser.add_argument("--aplicar", action="store_true")
    args = parser.parse_args()
    tk = token()
    transacao = pedir(tk, API + BASE + ":beginTransaction", "POST", {})["transaction"]
    try:
        operacoes = preparar(tk, args.aluno, args.treinador, args.acao == "vincular", transacao)
    except Exception:
        pedir(tk, API + BASE + ":rollback", "POST", {"transaction": transacao})
        raise
    if operacoes and args.aplicar:
        pedir(tk, API + BASE + ":commit", "POST", {"writes": operacoes, "transaction": transacao})
        print("Vínculo e auditoria registrados.")
    else:
        pedir(tk, API + BASE + ":rollback", "POST", {"transaction": transacao})
        print("Simulação concluída." if operacoes else "Estado já atendido.")


if __name__ == "__main__":
    main()
