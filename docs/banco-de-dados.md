# Movê · Banco de dados e papéis

Registro das decisões do back do aplicativo. Banco: Firestore `geral` (projeto Firebase `myfit-cb1dc`, região `southamerica-east1`).
Situação em 21/12/2026: **fases 1 e 2 concluídas**. Fase 1: bancos e plano carregados por `tools/seed_firestore.py`, regras publicadas. Fase 2: o app espelha o estado e as sessões em `usuarios/{uid}` (arquivo local `estado.json` continua sendo a fonte; sincronização em segundo plano, com fila offline do SDK; arquivo `Sync.kt` e bloco de backup em `Data.kt`). O plano ainda vem de `app/src/main/assets/plano.json`. Fases 3 a 5 pendentes.

## 1. Papéis

| Papel | Quem | Pode |
|---|---|---|
| **aluno** | Tiago (hoje o único usuário) | Ver o próprio plano, registrar sessões, ver os bancos |
| **treinador** | Gabriel Cardoso Camargo (CREF 046325-G PR) e outros que se cadastrarem | Montar planos dos seus alunos, usar os bancos, vincular vídeos próprios, solicitar novos exercícios |
| **admin (plataforma)** | Tiago | Aprovar ou recusar solicitações, manter os bancos oficiais |

O papel fica em `usuarios/{uid}.papel`. Hoje só a conta `tiagobrasilll@gmail.com` entra no app; abrir para outras pessoas é uma decisão futura.

## 2. Regra de negócio (decidida em 21/12/2026)

- **Nomes de treino e técnicas são de todos.** Ficam em bancos globais, iguais para qualquer treinador.
- **Exercícios também são globais.** Existe um único banco de exercícios.
- **Vídeos do Gabriel são os vídeos oficiais da plataforma** (`origem: "oficial"`).
- **Treinador cadastrado** pode:
  1. usar tudo o que está nos bancos;
  2. **vincular vídeos próprios** a um exercício que já existe (visíveis só para ele e seus alunos, ou para a plataforma, conforme escolher);
  3. **solicitar o cadastro de um exercício** que não existe: envia o **nome** e o **vídeo da execução**, e decide se o vídeo será **da plataforma** (disponível a todos) ou **só dele**.
- **Qual vídeo o aluno vê:** primeiro os do treinador dele para aquele exercício, depois os oficiais (do mais novo ao mais antigo).

## 3. Coleções

```
treinadores/{id}                  nome, cref, uid (login, quando houver), criadoEm
usuarios/{uid}                    nome, email, papel, treinadorId, sequencia[], proximo, microciclo, criadoEm
usuarios/{uid}/sessoes/{id}       letra, inicio, fim, microciclo, planoId, cargas{}, feitos[], maquinas{}, relato

tiposTreino/{id}                  nome (Push, Pull, Legs…), descricao            [global]
tecnicas/{id}                     nome, descricao                                [global]
tecnicas/{id}/videos/{id}         (mesmo formato dos vídeos de exercício)
exercicios/{id}                   nome, grupo, tipo (carga | tempo | preparo), aliases[], ativo   [global]
exercicios/{id}/videos/{id}       youtubeId, titulo, origem (oficial | treinador), donoId,
                                  visibilidade (plataforma | privado), ordem, criadoEm

planos/{id}                       treinadorId, alunoId, nome, vigencia, observacoesGerais[], planejamento,
                                  microciclos[] {n, meta, pctMin, pctMax, aviso}
planos/{id}/treinos/{letra}       nome, tipoTreinoId, nota[], itens[] {exercicioId, ordem, series[], tempo,
                                  descanso, tecnicaId, notas[]}

solicitacoes/{id}                 tipo (exercicio | tecnica), treinadorId, nome, youtubeId,
                                  visibilidadeVideo (plataforma | privado), status (pendente | aprovada | recusada),
                                  motivoRecusa, resolvidoPor, resolvidoEm, exercicioId (preenchido ao aprovar)
```

Todo documento dos bancos e dos planos leva `treinadorId`/`donoId`, para ligar ao cadastro do treinador quando ele existir, sem migrar nada.

## 4. Fluxo da solicitação de exercício

1. O treinador não acha o exercício e abre **"Solicitar cadastro"**: nome do exercício + link do vídeo + escolha **"Disponibilizar para todos"** ou **"Só para mim"**.
2. Cria-se `solicitacoes/{id}` com `status: "pendente"`.
3. O admin aprova ou recusa (com motivo).
4. **Aprovada:** cria-se `exercicios/{id}` (global) e o vídeo entra em `exercicios/{id}/videos` com a visibilidade escolhida. O exercício fica disponível a todos, mas o vídeo "só meu" continua privado ao treinador.
5. **Recusada:** o treinador vê o motivo e pode reenviar.

## 5. Regras de segurança (rascunho)

- Banco global (`exercicios`, `tecnicas`, `tiposTreino`): leitura para qualquer usuário logado; escrita só admin.
- `.../videos`: ler se `visibilidade == "plataforma"`, ou se `donoId == uid`, ou se o usuário é aluno desse treinador. Treinador cria vídeos com `donoId == uid`. Oficiais só admin.
- `planos`: treinador lê e escreve os seus; aluno só lê o dele.
- `usuarios/{uid}` e `sessoes`: só o próprio usuário (e o treinador dele, leitura).
- `solicitacoes`: treinador cria e lê as suas; admin lê e resolve.
- Continua valendo `email_verified == true`. O arquivo `firestore.rules` publicado hoje é o provisório (só a conta do Tiago).

## 6. Fases

1. **Carga inicial** por script a partir de `tools/build_data.py`: `treinadores/gabriel`, 55 exercícios, técnicas, plano atual e os vídeos do canal como oficiais. Publicar as regras.
2. **Sincronização do aluno:** estado e sessões no Firestore, com cache offline do SDK; ao entrar num celular novo, o app baixa tudo.
3. **App lê o plano e os bancos do Firestore** (o plano em `assets` fica como reserva offline).
4. **Visão do treinador:** montar plano, escolher exercícios dos bancos, vincular vídeos, solicitar cadastro.
5. **Painel do admin:** aprovar e recusar solicitações.

## 7. Em aberto

- Login do Gabriel e de outros treinadores (e-mail e senha, Google) e a tela de convite do aluno.
- Se o plano pode ter treinos além de A a E e quantos dias por semana.
- Limite de vídeos por exercício e por treinador.
- Moderação do conteúdo dos vídeos enviados como "da plataforma".
