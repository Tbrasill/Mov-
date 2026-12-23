"""Contratos de acesso do Movê no emulador Firestore (somente dados fictícios)."""
import base64
import json
import os
from pathlib import Path
import sys
import time
import unittest
from unittest.mock import patch
import urllib.error
import urllib.request

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "tools"))
import publicar
import vinculos


PROJECT = "demo-move"
HOST = "127.0.0.1:8186"
BASE = f"http://{HOST}/v1/projects/{PROJECT}/databases/geral/documents/"
SESSION = dict(id=42, letra="A", inicio=42, fim=None, cargas={}, feitos=[],
               microciclo=1, relato="", maquinas={}, reps={})
PROFILE = dict(papel="aluno", nome="Teste", email="alice@example.test",
               sequencia=["A"], proximo=0, microciclo=1, atualizadoEm=42,
               atual=None, cardios=[], cardiosApagados=[], motivos={})


def field(value):
    if isinstance(value, dict):
        return {"mapValue": {"fields": {k: field(v) for k, v in value.items()}}}
    if isinstance(value, list):
        return {"arrayValue": {"values": [field(v) for v in value]}}
    kind = {str: "string", bool: "boolean", int: "integer", type(None): "null"}
    return {kind[type(value)] + "Value": value}


def mock_auth(uid, **claims):
    # Identidade fictícia do emulador, com as claims usadas pelas regras.
    def encode(data):
        return base64.urlsafe_b64encode(json.dumps(data).encode()).decode().rstrip("=")

    now = int(time.time())
    payload = dict(sub=uid, user_id=uid, aud=PROJECT, iat=now, exp=now + 3600,
                   iss=f"https://securetoken.google.com/{PROJECT}",
                   email=f"{uid}@example.test", email_verified=True)
    payload.update(claims)
    return encode({"alg": "none", "typ": "JWT"}) + "." + encode(payload) + "."


class Rules(unittest.TestCase):
    def access(self, path, uid, data=None, *, status=200, method=None, **claims):
        headers = {"Content-Type": "application/json"}
        if uid:
            auth = "owner" if uid == "fixture" else mock_auth(uid, **claims)
            headers["Authorization"] = "Bearer " + auth
        body = None if data is None else json.dumps(field(data)["mapValue"]).encode()
        method = method or ("GET" if data is None else "PATCH")
        request = urllib.request.Request(BASE + path, body, headers, method=method)
        try:
            with urllib.request.urlopen(request, timeout=15) as response:
                actual = response.status
                message = ""
        except urllib.error.HTTPError as error:
            actual = error.code
            message = error.read().decode()[:400]
        self.assertEqual(actual, status, f"{uid} {method} {path}: {message}")

    def setUp(self):
        self.assertEqual(os.getenv("FIRESTORE_EMULATOR_HOST"), HOST)
        self.assertEqual(os.getenv("GCLOUD_PROJECT"), PROJECT)
        for path, data in {
            "usuarios/alice": PROFILE,
            "usuarios/bob": {"papel": "aluno"},
            "usuarios/coach": {"papel": "treinador"},
            "usuarios/staff": {"papel": "admin"},
            "usuarios/alice/sessoes/42": SESSION,
            "planos/p": {"alunoId": "alice"},
            "planos/alimentacao-alice": {"alunoId": "alice", "diario": "teste"},
            "planos/notas-alimentacao-alice": {"alunoId": "alice", "notas": "teste"},
            "planos/treino-12-tiago": {"alunoId": "alice"},
            "planos/p/treinos/A": {"nome": "Teste"},
            "app/versao": {"versionCode": 1},
            "app/versao/partes/1-0": {"dados": "teste"},
        }.items():
            self.access(path, "fixture", data)

    def test_membership(self):
        for path in ["app/versao", "app/versao/partes/1-0"]:
            self.access(path, "alice")
            self.access(path, None, status=403)
            self.access(path, "unknown", status=403)
            self.access(path, "bob", status=403)
            self.access(path, "alice", email_verified=False, status=403)
            self.access(path, "staff", {}, admin=True, status=403)
        self.access("app/versao/partes", "alice", status=403)
        self.access("app/versao/partes/2-0", "alice", status=403)
        for path in ["publicacoes/1", "operacoes/publicacao", "auditoria/evento"]:
            self.access(path, "staff", admin=True, status=403)
        self.access("usuarios/alice", "fixture", dict(PROFILE, ativo=False))
        for path in ["app/versao", "usuarios/alice", "usuarios/alice/sessoes"]:
            self.access(path, "alice", status=403)

    def test_sync(self):
        self.access("usuarios/alice", "alice", dict(PROFILE, atual=SESSION))
        self.access("usuarios/alice", "alice", PROFILE)
        self.access("usuarios/alice/sessoes", "alice")
        path = "usuarios/alice/sessoes/42"
        self.access(path, "alice", method="DELETE")
        self.access(path, "alice", SESSION)
        self.access(path, "alice", dict(SESSION, fim=123))
        # Versão nova: partes e ajustes são opcionais; o formato anterior segue aceito acima.
        novo = dict(SESSION, partes={"Supino#3": [{"kg": "22.5", "reps": "8"}]}, ajustes={"Supino#3": "=3"})
        self.access(path, "alice", novo)
        self.access("usuarios/alice", "alice", dict(PROFILE, atual=novo))
        for change in [dict(partes=[]), dict(ajustes="sobe")]:
            self.access(path, "alice", SESSION | change, status=403)
        for change in [dict(id=43), dict(relato=[]), dict(extra=True)]:
            self.access(path, "alice", SESSION | change, status=403)
        for change in [dict(papel="admin"), dict(ativo=True), dict(planoId="x"),
                       dict(treinadorId="x"), dict(nome=1), dict(atual={}),
                       dict(email="other@example.test"), dict(extra=True)]:
            self.access("usuarios/alice", "alice", PROFILE | change, status=403)
        self.access("usuarios/unknown", "unknown", PROFILE, status=403)
        self.access("usuarios", "alice", status=403)

    def test_privacy(self):
        for path in ["usuarios/alice", "usuarios/alice/sessoes/42",
                     "planos/p", "planos/p/treinos/A", "planos/notas-alimentacao-alice"]:
            self.access(path, "alice")
            self.access(path, "bob", status=403)
            self.access(path, "staff", admin=True, status=403)
            self.access(path, "coach", status=403)
            self.access(path, "bob", {}, status=403)
        self.access("planos/p/treinos", "alice")
        self.access("planos/p/treinos", "bob", status=403)
        self.access("usuarios/alice/sessoes/42", "bob", method="DELETE", status=403)

    def test_plano_diario_privado(self):
        caminho = "planos/alimentacao-alice"
        self.access(caminho, "alice")
        for pessoa in [None, "bob", "coach", "staff"]:
            self.access(caminho, pessoa, status=403)
        self.access(caminho, "alice", email_verified=False, status=403)
        self.access("planos", "alice", status=403)
        self.access(caminho, "alice", {"diario": "outra"}, status=403)
        self.access("usuarios/alice", "fixture", dict(PROFILE, ativo=False))
        self.access(caminho, "alice", status=403)

    def test_auditoria_de_vinculo(self):
        api = f"http://{HOST}/v1/"
        base = BASE[len(api):].rstrip("/")
        with patch.object(vinculos, "API", api), patch.object(vinculos, "BASE", base):
            def aplicar(ativo):
                tx = publicar.pedir("owner", BASE[:-1] + ":beginTransaction", "POST", {})["transaction"]
                writes = vinculos.preparar("owner", "alice", "coach", ativo, tx)
                if writes:
                    publicar.pedir("owner", BASE[:-1] + ":commit", "POST", {"transaction": tx, "writes": writes})
                else:
                    publicar.pedir("owner", BASE[:-1] + ":rollback", "POST", {"transaction": tx})
                return writes

            link, audit = aplicar(True)
            self.assertEqual(aplicar(True), [])
            path = link["update"]["name"][len(base) + 1:]
            event = audit["update"]["name"][len(base) + 1:]
            self.access(path, "coach")
            self.access(event, "fixture")
            self.access(event, "coach", status=403)
            self.assertEqual(len(aplicar(False)), 2)
            self.access(path, "coach", status=403)

    def test_roles_and_links(self):
        path = "vinculos/v"
        link = dict(alunoUid="alice", treinadorUid="coach", ativo=True)
        self.access(path, "alice", link, status=403)
        self.access(path, "fixture", link)
        self.access(path, "coach")
        self.access(path, "alice")
        self.access(path, "bob", status=403)
        self.access("usuarios/alice/sessoes", "coach", status=403)
        self.access(path, "fixture", dict(link, ativo=False))
        self.access(path, "coach", status=403)
        self.access("exercicios/x", "staff", {}, status=403)
        self.access("exercicios/x", "staff", {"nome": "Teste"}, admin=True)
        self.access("exercicios", "alice")
        self.access("tecnicas", "alice")
        self.access("auditoria/evento", "staff", {}, admin=True, status=403)
        request = dict(treinadorId="coach", status="pendente", nome="Teste",
                       tipo="tecnica", youtubeId="x", visibilidadeVideo="privado")
        self.access("solicitacoes/y", "coach", dict(request, status="aprovada"), status=403)
        self.access("solicitacoes/y", "alice", request, status=403)
        self.access("solicitacoes/y", "coach", request)


if __name__ == "__main__":
    unittest.main(verbosity=2)
