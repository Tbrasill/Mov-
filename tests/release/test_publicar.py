"""Ensaios offline do protocolo de atualização do Movê."""
import base64
import hashlib
import unittest
from unittest.mock import patch

from tools import publicar as p


def manifesto(codigo, apk):
    return {
        "versionCode": p.valor(codigo),
        "versionName": p.valor("teste"),
        "partes": p.valor(1),
        "sha256": p.valor(hashlib.sha256(apk).hexdigest()),
    }


class PublicacaoTest(unittest.TestCase):
    def setUp(self):
        self.anterior = {"updateTime": "t1", "fields": manifesto(1, b"anterior")}
        self.nova = manifesto(2, b"novo")
        self.parte = {"fields": {"dados": {"bytesValue": base64.b64encode(b"novo").decode()}}}

    @patch.object(p, "pedir")
    def test_recusa_downgrade_antes_de_escrever(self, pedir):
        pedir.return_value = self.anterior
        with self.assertRaisesRegex(SystemExit, "versionCode"):
            p.publicar("teste", b"anterior", self.anterior["fields"], "abc", None, "t2")
        pedir.assert_called_once_with("teste", p.API + p.ATIVA)

    @patch.object(p, "pedir")
    def test_falha_no_upload_preserva_manifesto_e_regras(self, pedir):
        pedir.side_effect = [self.anterior, None, {}, self.parte]
        with self.assertRaisesRegex(SystemExit, "hash"):
            p.publicar("teste", b"outro", manifesto(2, b"outro"), "abc", None, "t2")
        self.assertEqual(len(pedir.call_args_list), 4)
        self.assertIn("/partes/2-0", pedir.call_args_list[2].args[1])

    @patch.object(p, "pedir")
    def test_preserva_versao_arquivada(self, pedir):
        pedir.side_effect = [self.anterior, {"fields": self.nova}]
        with self.assertRaisesRegex(SystemExit, "arquivada"):
            p.publicar("teste", b"novo", self.nova, "abc", None, "t2")
        self.assertEqual(pedir.call_count, 2)

    @patch.object(p, "pedir")
    def test_promocao_atomica_com_auditoria_e_recuperacao_do_legado(self, pedir):
        pedir.side_effect = [None, {}]
        p.promover("teste", self.nova, self.anterior, "abc", "r1", "t2")
        _, url, metodo, corpo = pedir.call_args.args
        self.assertEqual((metodo, url), ("POST", p.API + p.BASE + ":commit"))
        trava, ativa, historico, legado = corpo["writes"]
        self.assertEqual(trava, {"delete": p.TRAVA, "currentDocument": {"updateTime": "t2"}})
        self.assertEqual(ativa["currentDocument"], {"updateTime": "t1"})
        self.assertEqual(ativa["update"]["fields"], self.nova)
        self.assertEqual(historico["currentDocument"], {"exists": False})
        self.assertEqual(historico["update"]["fields"]["commit"], p.valor("abc"))
        self.assertEqual(legado["update"]["fields"], self.anterior["fields"])

    @patch.object(p, "pedir")
    def test_trava_ativa_impede_segundo_publicador(self, pedir):
        pedir.return_value = {"updateTime": "t2"}
        with self.assertRaisesRegex(SystemExit, "em curso"):
            with p.exclusividade("teste", "abc", None):
                self.fail("entrada concorrente")
        self.assertEqual(pedir.call_count, 1)

    @patch.object(p, "pedir")
    def test_interrupcao_libera_apenas_trava_propria(self, pedir):
        pedir.side_effect = [None, {"updateTime": "t2"}, {"updateTime": "t3"}]
        with self.assertRaises(TimeoutError):
            with p.exclusividade("teste", "abc", None):
                raise TimeoutError()
        self.assertEqual(pedir.call_count, 3)

    @patch.object(p, "pedir")
    @patch.object(p, "regras_ativas", return_value=("r1", "regra externa"))
    @patch.object(p, "git", return_value="regra antiga")
    def test_divergencia_de_regras_interrompe_antes_da_troca(self, git, regras, pedir):
        with self.assertRaisesRegex(SystemExit, "base-regras"):
            p.publicar_regras("teste", "abcdef1")
        pedir.assert_not_called()

    @patch.object(p, "pedir")
    def test_rejeita_manifesto_acima_do_limite_do_android(self, pedir):
        self.nova["partes"] = p.valor(257)
        with self.assertRaisesRegex(SystemExit, "Quantidade"):
            p.baixar("teste", self.nova)
        pedir.assert_not_called()

    @patch.object(p, "verificar_apk", return_value=(2, "teste"))
    @patch.object(p, "regras_ativas", return_value=("r1", "regras"))
    @patch.object(p, "publicar_regras", return_value="r1")
    @patch.object(p, "pedir")
    def test_rele_manifesto_e_partes_depois_de_publicar(self, pedir, publicar_regras, regras, verificar):
        pedir.side_effect = [self.anterior, None, {}, self.parte, self.anterior, {}, {"fields": self.nova}, self.parte]
        p.publicar("teste", b"novo", self.nova, "abc", None, "t2")
        verificar.assert_called_once_with(b"novo")
        self.assertEqual(pedir.call_args.args[1], f"{p.API}{p.ATIVA}/partes/2-0")
