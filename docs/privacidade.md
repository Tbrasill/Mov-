# Privacidade e LGPD no Movê

Registro interno de engenharia iniciado em 21/12/2026. A primeira análise cobre os arquivos locais, inclusive mudanças em andamento. A configuração publicada e os contratos com fornecedores ainda precisam de confirmação. O repositório contém [documentação do banco](banco-de-dados.md). Nenhum aviso de privacidade público foi localizado nele.

## Base de consulta da Íris

A [conversa integral](conversa-lgpd-move.md), preservada do commit `d168b47` da branch `docs/conversa-lgpd-move`, reúne 15 mensagens. Use o [plano de evolução](banco-de-dados.md#privacidade-na-evolução-do-movê) para identificar a fase aplicável. A mensagem 06 esclarece que a expansão pode nunca ocorrer. As mensagens 10 e 11 registram o caráter exploratório das propostas.

| Tema da mudança | Trechos da conversa para consultar |
|---|---|
| Coleta, dados sensíveis, finalidades, retenção e direitos | Mensagem 01, seções 2 a 6 e 19. Mensagem 05, seções 2 a 4 e 10 a 11 |
| Acesso, armazenamento, exclusão, backups e incidentes | Mensagem 01, seções 18 e 21 a 22. Mensagem 05, seções 7 e 12 |
| Profissionais, alunos, menores e controles de privacidade | Mensagem 05, seções 3 a 6 e 14 |
| Assinaturas, métricas, publicidade e lojas | Mensagem 05, seções 8 a 11 e 15 a 17 |
| Avisos, termos e registros internos | Mensagem 01, seções 14 a 17. Mensagem 05, seção 13 |

Em cada parecer, indique o trecho pertinente e confronte a proposta com o comportamento observado. Valide prazos, hipóteses legais e políticas das lojas em fontes oficiais vigentes antes de recomendá-los. Registre mudanças de decisão no histórico deste documento, preservando a transcrição original.

## Roteiro de revisão de privacidade

A cada implementação, TARS fornece a Íris (`lgpd`) a descrição, o diff completo pertinente, inclusive arquivos novos, e evidências sanitizadas. Para mudança de tratamento, consulte também na definição da solução. Reavalie correções que alterem os fluxos.

1. Compare o antes e o depois para coleta, inferência, finalidade, acesso, compartilhamento, armazenamento, transferência, retenção e eliminação. Inclua SDKs, permissões, telemetria, cache, exportação, restauração e textos de interface. Verifique quem é afetado, inclusive menores quando aplicável.
2. Confirme contexto de uso, responsáveis, necessidade de cada campo, alternativas menos invasivas, transparência, direitos e hipótese legal aplicável. Avalie separadamente informações que revelem saúde ou biometria vinculada a uma pessoa. Verifique o dado efetivamente recebido pelo app.
3. Descreva o cenário de dano ao titular, evidência no arquivo ou teste, probabilidade, impacto e controles existentes. Priorize como alto quando houver risco plausível de exposição sensível, acesso entre contas ou dano grave, médio para efeitos relevantes e limitados, baixo para efeitos menores facilmente reversíveis. Justifique a avaliação e explicite incertezas. Avise TARS imediatamente sobre exposição ativa ou risco grave. Escale possíveis incidentes para avaliação do responsável.
4. Recomende a correção mínima, responsável, momento de execução, teste de aceitação e risco residual. Em alto risco, avalie a necessidade de relatório de impacto (RIPD) e destaque decisões para o responsável e assessoria jurídica. Confira as fontes oficiais vigentes antes de concluir questões legais.
5. Para cada documento afetado, indique caminho ou título, seção, trecho proposto, motivo e pendências. Confira este inventário, a documentação do banco, avisos no app e na loja, política de privacidade, termos, registros de operações, retenção, contratos e RIPD quando aplicáveis. Identifique documentos ausentes ou externos sem acesso. TARS atualiza a documentação interna pertinente no mesmo trabalho e submete decisões em aberto ao responsável. Publicação depende do escopo autorizado.
6. Na entrega, informe o impacto, riscos e prioridades, ações aplicadas e sugeridas, documentos alterados e pendentes, testes e lacunas. Sem alteração de tratamento, registre a justificativa na entrega. Atualize o histórico abaixo quando mudar o inventário, um risco ou uma decisão. Use apenas exemplos sintéticos.

## Inventário inicial

Os caminhos Kotlin abaixo são relativos a `app/src/main/java/br/com/tiago/treino/`.

| Fluxo e finalidade | Dados e destino observados | Evidência e pontos a confirmar |
|---|---|---|
| Identificação e acesso | Conta Google, e-mail, UID e nome via Firebase Auth. Nome e foto personalizados no dispositivo | Login.kt e Perfil.kt. Conferir descarte das preferências e de perfil.jpg ao remover uma conta |
| Plano e continuidade do treino | Plano em cache, histórico, cardio, motivos e estado local. Nome, e-mail, progresso e sessões sincronizados em usuarios/{uid} e sua subcoleção sessoes | Data.kt e Sync.kt. Avaliar necessidade de cada campo e informações de saúde em relatos livres |
| Controle de acesso | Regras locais permitem leitura de perfil e sessões pelo titular habilitado e pelo administrador | firestore.rules. Conferir regras implantadas, necessidade do acesso administrativo e segregação por conta |
| Desbloqueio no dispositivo | Bloqueio.kt em desenvolvimento usa BiometricPrompt e recebe resultado de autenticação | Conferir comportamento ao retomar e trocar de conta. O callback observado não demonstra coleta de um molde biométrico pelo Movê |

## Riscos e decisões em aberto

| Prioridade inicial | Evidência e risco ao titular | Melhoria e verificação |
|---|---|---|
| Alta antes de habilitar outras contas | Data.kt e Perfil.kt usam estado.json, plano_remoto.json, perfil.jpg e preferências sem UID no nome. A restrição atual de login reduz a probabilidade. Uma troca futura pode expor treino ou foto de outra pessoa | Engenharia deve isolar os dados por conta ou garantir limpeza segura. Testar A → saída → B, offline, reinício e sincronização com dados fictícios. Confirmar ausência de exibição e envio cruzados |
| Média | AndroidManifest.xml permite backup. O conjunto efetivamente copiado e restaurado depende das regras e do dispositivo. Uma restauração pode reintroduzir dados antigos | Engenharia deve verificar inclusões e exclusões, minimizar cópias e testar restauração e transferência entre aparelhos antes de decidir a configuração |
| Média, reavaliar se houver dados de saúde | Data.kt envia nome, e-mail, motivos e histórico. A leitura administrativa amplia a exposição potencial. Há exclusão de sessões, mas falta evidência do ciclo completo de descarte | Produto e engenharia devem justificar campos e acessos, definir prazos e testar exclusão, reconexão e restauração sem reaparecimento indevido |

O risco residual dos três cenários depende dos testes indicados. Nenhuma exposição real foi comprovada nesta revisão.

## Decisões documentais

Antes de ampliar o uso, esclarecer se o tratamento é exclusivamente particular e sem finalidade econômica por pessoa natural ou envolve prestação de serviço e outros responsáveis. Confirmar controlador, operadores, finalidades, bases aplicáveis, retenção, canal de direitos, fornecedores e eventuais transferências internacionais. Verificar se há documentos vigentes fora deste repositório. Usar os resultados para redigir ou corrigir as seções de dados coletados, compartilhamento, exclusão e contato do aviso de privacidade.

Referências para análise de aplicabilidade, dados sensíveis, princípios, direitos, registros, segurança e impacto. [Lei 13.709/2018, arts. 4º a 7º, 9º, 11, 15 a 18, 33, 37, 38 e 46](https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2018/lei/l13709.htm) · [Orientações da ANPD sobre RIPD](https://www.gov.br/anpd/pt-br/canais_atendimento/agente-de-tratamento/relatorio-de-impacto-a-protecao-de-dados-pessoais-ripd)

## Histórico

- 21/12/2026 — Incorporação da conversa ao plano e aos dois perfis da Íris. A revisão passa a distinguir correções atuais de recomendações para uma eventual expansão. A mudança trata da documentação e das instruções de revisão.

- 21/12/2026 — Criação dos perfis e instruções de revisão. A mudança de governança acrescenta orientação para minimizar dados nos pareceres. O inventário e os riscos acima refletem a leitura inicial do app, com validação operacional pendente.
