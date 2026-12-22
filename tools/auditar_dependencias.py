"""Consulta somente coordenadas Maven públicas do APK no OSV."""
import json
from pathlib import Path
import urllib.request


def main():
    lock = Path("app/gradle.lockfile").read_text().splitlines()
    consultas = []
    for linha in lock:
        if linha.endswith("=releaseRuntimeClasspath"):
            nome, versao = linha.split("=")[0].rsplit(":", 1)
            consultas.append({"package": {"ecosystem": "Maven", "name": nome}, "version": versao})
    if not consultas:
        raise SystemExit("Sem dependências travadas para release.")
    req = urllib.request.Request("https://api.osv.dev/v1/querybatch",
                                 data=json.dumps({"queries": consultas}).encode(),
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=60) as resposta:
        resultados = json.load(resposta)["results"]
    if len(resultados) != len(consultas):
        raise SystemExit("Consulta OSV incompleta.")
    achados = []
    for consulta, resultado in zip(consultas, resultados):
        for aviso in resultado.get("vulns", []):
            achados.append(f"{consulta['package']['name']} {consulta['version']} {aviso['id']}")
    if achados:
        raise SystemExit("\n".join(achados))
    print(f"{len(consultas)} dependências conferidas no OSV.")


if __name__ == "__main__":
    main()
