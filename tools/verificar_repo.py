"""Inspeciona os arquivos do índice Git, inclusive no CI, sem exibir conteúdo."""
import hashlib
import re
import subprocess
from pathlib import PurePosixPath

WRAPPER = "gradle/wrapper/gradle-wrapper.jar"
SHA = "81a82aaea5abcc8ff68b3dfcb58b3c3c429378efd98e7433460610fecd7ae45f"
SEGREDO = re.compile(
    rb"-----BEGIN (?:[A-Z0-9 ]+ )?PRIVATE KEY-----|github_pat_[A-Za-z0-9_]{40,}|"
    rb"gh[pousr]_[a-zA-Z0-9]{36,}|\"type\"\s*:\s*\"service_account\"|"
    rb"\"(?:private_key|refresh_token)\"\s*:\s*\"[^\"\n]{16,}\""
)


def indice(caminho):
    return subprocess.check_output(["git", "show", ":" + caminho])


def main():
    erros = []
    if hashlib.sha256(indice(WRAPPER)).hexdigest() != SHA:
        erros.append("Gradle Wrapper divergente da versão oficial validada")
    caminhos = subprocess.check_output(["git", "ls-files", "-z"]).decode().split("\0")
    for caminho in filter(None, caminhos):
        nome = PurePosixPath(caminho).name.lower()
        if (nome.endswith((".jks", ".keystore", ".p12", ".key", ".pem", ".log", ".apk", ".aab"))
                or nome in ("local.properties", ".env") or
                (nome.startswith(".env.") and nome != ".env.example")):
            erros.append("Arquivo local no índice: " + caminho)
        elif SEGREDO.search(indice(caminho)):
            erros.append("Possível segredo: " + caminho)
    if erros:
        raise SystemExit("\n".join(erros))
    print("Índice e integridade do Wrapper conferidos.")


if __name__ == "__main__":
    main()
