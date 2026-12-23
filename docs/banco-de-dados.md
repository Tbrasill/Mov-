# Movê · Banco de dados e papéis

Registro das decisões do back do aplicativo. Banco: Firestore `geral` (projeto Firebase `myfit-cb1dc`, região `southamerica-east1`).
Situação em 21/12/2026: **fases 1 a 3 concluídas**. Fase 1: bancos e plano carregados por `tools/seed_firestore.py`. Fase 2: o app espelha o estado e as sessões em `usuarios/{uid}` (o arquivo local `estado.json` continua sendo a fonte; `Sync.kt` e o bloco de backup em `Data.kt`). Fase 3: o app baixa o plano do Firestore e guarda uma cópia; `assets/plano.json` é a reserva. Fases 4 e 5 pendentes.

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
usuarios/{uid}                    nome, email, papel, treinadorId, sequencia[], proximo, microciclo, criadoEm,
                                  cardios[] {id, quando, minutos, sessaoId?, tipo?}, cardiosApagados[], motivos{dia: texto}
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

### Sessão de treino

`usuarios/{uid}/sessoes/{id}` e o campo `atual` aceitam dois mapas opcionais, pela chave `exercício#série`: `partes` (lista de `{kg, reps}` de drop, pausa ou bloco) e `ajustes` (`sobe`, `desce` ou `=N`). O app só envia os campos quando usados. As regras novas precisam estar ativas antes da distribuição da versão 0.5.7, ou o backup dessas sessões é recusado. A versão anterior continua compatível, mas não mostra esses campos. Se ela regravar uma sessão que os contém, eles se perdem no servidor.

## 4. Fluxo da solicitação de exercício

1. O treinador não acha o exercício e abre **"Solicitar cadastro"**: nome do exercício + link do vídeo + escolha **"Disponibilizar para todos"** ou **"Só para mim"**.
2. Cria-se `solicitacoes/{id}` com `status: "pendente"`.
3. O admin aprova ou recusa (com motivo).
4. **Aprovada:** cria-se `exercicios/{id}` (global) e o vídeo entra em `exercicios/{id}/videos` com a visibilidade escolhida. O exercício fica disponível a todos, mas o vídeo "só meu" continua privado ao treinador.
5. **Recusada:** o treinador vê o motivo e pode reenviar.

## 5. Segurança

O contrato do banco `geral` fica em [firestore.rules](../firestore.rules). Os papéis da seção 1 descrevem o produto planejado. O app pessoal continua restrito à conta verificada do titular.

- Acesso por UID com e-mail verificado e perfil provisionado de aluno, treinador ou administrador. Perfis legados sem `ativo` continuam habilitados. Definir `ativo=false` revoga acesso remoto. O cache local exige tratamento próprio.
- Cada titular lê seu perfil, plano e sessões e grava apenas campos permitidos de sincronização com tipos validados. Listas e mapas internos ainda precisam de validação por item antes da abertura a terceiros.
- A permissão administrativa no cliente exige a claim `admin=true` e conta habilitada. Abrange o catálogo e solicitações. Perfis, planos, publicações e vínculos são administrados pelo servidor com IAM. A leitura de histórico no cliente é exclusiva do titular.
- `vinculos/{id}` associa aluno e treinador. Os participantes podem consultar o vínculo ativo pelo identificador. A concessão de acesso ao histórico exige decisão separada. O registro administrativo em `auditoria/{evento}` guarda a referência pseudonimizada, o estado, o commit e a hora do servidor.
- Para simular use `python3 tools/vinculos.py vincular --aluno UID_ALUNO --treinador UID_TREINADOR` ou troque a ação por `revogar`. Use identificadores autorizados em ambiente privado. A gravação exige `--aplicar`. Uma transação lê os participantes, confere os papéis na ativação e grava o vínculo com o evento. Repetições do mesmo estado dispensam nova escrita.
- O manifesto e as partes da versão ativa estão restritos ao titular do plano pessoal. Recuperação de versões anteriores e consulta à auditoria exigem IAM. Consulte o [guia de entrega](engineering/publicacao.md).

## 6. Fases

1. **Carga inicial** por script a partir de `tools/build_data.py`: `treinadores/gabriel`, 49 exercícios, técnicas, plano atual e os vídeos do canal como oficiais. Publicar as regras.
2. **Sincronização do aluno:** estado e sessões no Firestore, com cache offline do SDK; ao entrar num celular novo, o app baixa tudo.
3. **App lê o plano e os bancos do Firestore** (o plano em `assets` fica como reserva offline).
4. **Visão do treinador:** montar plano, escolher exercícios dos bancos, vincular vídeos, solicitar cadastro.
5. **Painel do admin:** aprovar e recusar solicitações.

### Privacidade na evolução do Movê

A [conversa integral sobre LGPD](conversa-lgpd-move.md) fundamenta este plano e as revisões da Íris. A [matriz de revisão](privacidade.md#base-de-consulta-da-íris) relaciona cada cenário aos trechos relevantes. A cada implementação, avalie o uso atual e registre recomendações de expansão com o evento que as torna pertinentes.

| Quando | O que avaliar | Evidência esperada |
|---|---|---|
| Uso pessoal atual, fases 1 a 3 | Campos sincronizados, acesso administrativo, backup, relatos, exclusão e recuperação do histórico | Identificar quem lê cada dado alterado e testar o fluxo afetado, inclusive offline quando pertinente |
| Antes de abrir outras contas, entre as fases 3 e 4 | Isolamento por UID, migração do histórico, restauração e descarte de arquivos locais | Testar duas contas fictícias no mesmo aparelho, após reinício e reconexão, preservando os dados do titular |
| Se avançar para as fases 4 e 5 | Convite, vínculo e revogação, acesso mínimo de treinador e administrador, documentos e direitos do titular | Testar acesso antes, durante e após o vínculo e registrar as permissões e finalidades |
| Se houver assinaturas, publicidade, métricas comerciais ou distribuição pública | Reavaliar finalidade, fornecedores, dados sensíveis, retenção, cancelamento, exclusão e declarações das lojas | Registrar a decisão por funcionalidade, os testes e as revisões documentais antes de ativá-la |

As hipóteses comerciais ficam em discussão. A Íris registra riscos já presentes mesmo quando a expansão continua incerta.

## 7. Em aberto

- Login do Gabriel e de outros treinadores (e-mail e senha, Google) e a tela de convite do aluno.
- Se o plano pode ter treinos além de A a E e quantos dias por semana.
- Limite de vídeos por exercício e por treinador.
- Moderação do conteúdo dos vídeos enviados como "da plataforma".

### Alimentação local

O arquivo privado por conta `alimentacao.json` guarda planos por letra da ficha ou descanso, receitas, refeições por data local e horário, a seleção de treino do dia e a lista de compras marcada. Não compõe `Estado`, exportação do treino, backup ou documentos do Firestore. Sem alteração de regras ou índices. Consulte [Alimentação](alimentacao.md) e [Privacidade](privacidade.md).

### Referência diária da conta

No banco geral, `planos/alimentacao-{uid}` contém alunoId e diario em JSON. O campo temNotas informa apenas disponibilidade. `planos/notas-alimentacao-{uid}` contém alunoId e notas em JSON. Gravação administrativa com o titular verificado. A regra existente para planos permite obter documento próprio e impede listagem e escrita do cliente. O módulo usa o UID da sessão verificada e confere alunoId. Consulta de notas exige servidor. Os documentos ficam fora da exportação de treino e não recebem consumo nem receitas. Excluir esses documentos requer ação administrativa.
