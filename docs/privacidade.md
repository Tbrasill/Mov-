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

Desde 0.5.1, a release pessoal habilita o Firebase Crashlytics para diagnosticar travamentos, ANRs e falhas técnicas. O SDK pode enviar rastros de execução, metadados do dispositivo, versão, identificadores de instalação e mensagens de falhas fatais. Em erros tratados, o Movê registra apenas a etapa e o tipo de exceção, uma vez por etapa e processo. Evite inserir conteúdo pessoal em mensagens de exceção. A coleta automática fica desativada em debug. Antes da expansão, reavalie finalidade, retenção, transparência e controles do titular.

Os caminhos Kotlin abaixo são relativos a `app/src/main/java/br/com/tiago/treino/`.

| Fluxo e finalidade | Dados e destino observados | Evidência e pontos a confirmar |
|---|---|---|
| Mi Fitness via Health Connect, opcional por categoria | Cardio a partir de exercícios, frequência cardíaca, sono, passos, distância e calorias ativas de com.xiaomi.wearable. Início, Calendário e detalhe consultam apenas cardio em primeiro plano após adesão. Em Evolução, o usuário abre um indicador habilitado por vez. Janela dos últimos sete dias, incluindo a noite do primeiro despertar, ou período do treino selecionado. Sem rotas, escrita ou acesso ampliado | MiFitness.kt, DadosMi.kt, LeituraMi.kt, Relogio.kt e PainelRelogio.kt. Só escolhas em mi-fitness.ativo por UID. Resumos em memória descartados ao pausar ou sair. Sem envio ao Firebase, relatórios ou diagnósticos explícitos. Desconectar limpa as escolhas. Revogar no Health Connect encerra a permissão do app. A origem é preservada |
| Evolução de treino | Frequência semanal, volume das séries com carga e repetições, máximos e variação de carga das séries marcadas | Progresso.kt usa sessões já registradas. Sem nova persistência, sincronização ou dependência do relógio |
| Dados físicos opcionais para consulta pessoal | Nascimento opcional para calcular anos completos localmente, peso em kg e altura em cm. A idade legada é preservada até remoção explícita ou substituição pela data. Apenas valores atuais em medidas.json, no diretório privado por UID, excluído do backup e da transferência | Perfil.kt e Medidas.kt. O usuário edita ou apaga cada valor e salva. Os dados permanecem no aparelho ao sair da conta e se perdem ao limpar o armazenamento. Ficam fora de sincronização, relatórios e diagnósticos explícitos |
| Identificação e acesso | Conta Google, e-mail, UID e nome via Firebase Auth. Nome e foto personalizados no dispositivo | Login.kt e Perfil.kt. Conferir descarte das preferências e de perfil.jpg ao remover uma conta |
| Plano e continuidade do treino | Plano em cache, histórico, cardio, motivos e estado local. Nome, e-mail, progresso e sessões sincronizados em usuarios/{uid} e sua subcoleção sessoes | Data.kt e Sync.kt. Avaliar necessidade de cada campo e informações de saúde em relatos livres |
| Controle de acesso | Leitura de perfil e sessões pelo titular habilitado. Acesso privilegiado de servidor depende de IAM | firestore.rules. Conferir regras implantadas, necessidade do acesso administrativo e segregação por conta |
| Desbloqueio no dispositivo | Bloqueio.kt usa BiometricPrompt e recebe resultado de autenticação | Conferir comportamento ao retomar e trocar de conta. O callback observado não demonstra coleta de um molde biométrico pelo Movê |

## Riscos e decisões em aberto

| Prioridade inicial | Evidência e risco ao titular | Melhoria e verificação |
|---|---|---|
| Alta antes de ampliar a distribuição | APK pessoal inclui plano e histórico em assets. A leitura do canal atual exige vínculo com o plano pessoal | Remover dados pessoais do pacote e validar um canal separado antes de incluir terceiros |
| Média | Estado, plano, nome e foto passam para noBackupFilesDir por UID. Arquivos em conflito ou ilegíveis podem ser preservados no aparelho | Testes cobrem isolamento e preservação. Validar restauração em aparelho e definir descarte após recuperação. A saída da conta mantém dados para retomada |
| Média | Backup automático desabilitado, com exclusões de transferência. A sincronização continua enviando dados de treino ao Firestore | Verificar comportamento em aparelhos de fabricantes distintos, minimizar campos e definir prazos de retenção e exclusão |
| Média | Vínculos e eventos de auditoria usam identificadores relacionáveis. APKs antigos ficam disponíveis à operação por IAM | Limitar IAM, revisar retenção por release e excluir resíduos de envio somente após comprovar que não servem à recuperação |

A versão pessoal usa o certificado histórico. Em distribuição futura, retirar os dados embarcados, separar o canal de assinatura, revisar SDKs e declarações das lojas e validar exclusão, revogação e acesso offline. A revogação remota não garante a remoção de cópias locais.

## Decisões documentais

Antes de ampliar o uso, esclarecer se o tratamento é exclusivamente particular e sem finalidade econômica por pessoa natural ou envolve prestação de serviço e outros responsáveis. Confirmar controlador, operadores, finalidades, bases aplicáveis, retenção, canal de direitos, fornecedores e eventuais transferências internacionais. Verificar se há documentos vigentes fora deste repositório. Usar os resultados para redigir ou corrigir as seções de dados coletados, compartilhamento, exclusão e contato do aviso de privacidade.

Referências para análise de aplicabilidade, dados sensíveis, princípios, direitos, registros, segurança e impacto. [Lei 13.709/2018, arts. 4º a 7º, 9º, 11, 15 a 18, 33, 37, 38 e 46](https://www.planalto.gov.br/ccivil_03/_ato2015-2018/2018/lei/l13709.htm) · [Orientações da ANPD sobre RIPD](https://www.gov.br/anpd/pt-br/canais_atendimento/agente-de-tratamento/relatorio-de-impacto-a-protecao-de-dados-pessoais-ripd)

## Histórico

- Após 0.5.2 — O Perfil separa conta, dados pessoais e dispositivos. A escolha de indicadores fica em rascunho até a confirmação. O pedido agrupado inclui apenas as permissões ausentes para categorias selecionadas. O Movê revalida permissões na retomada. A escolha fica pausada se o sistema negar o acesso. O resumo do Perfil mostra a quantidade autorizada, sem consultar medições. Sem integração de balança ou novas fontes de dados nesta mudança.

- Após 0.5.2 — Data de nascimento aumenta a possibilidade de identificação. Manter o dado opcional por conta, fora da nuvem e dos relatórios. Validar migração e exclusão sem restaurar a idade antiga. A consulta de métricas por tela limita a exposição. O histórico por exercício reaproveita datas, cargas e repetições das sessões existentes. O protocolo Advisor recebe somente resumos sanitizados e as prévias usam dados fictícios.

- 22/12/2026 — 0.5.2. Cada categoria exige escolha da conta e permissão do sistema. Sem migração automática de autorizações. A tela Perfil deixa de exibir status de backup. A sincronização de registros manuais continua. A associação do relógio por horário é estimada e divergências de classificação ou registros incompletos podem alterar totais. Conferir isolamento e permissões parciais em aparelho. Ver [roteiro de validação](relogio.md).

- 22/12/2026 — Mi Fitness em uso pessoal. A permissão Android vale para o aplicativo no perfil do dispositivo. A adesão é separada por conta do Movê. Há risco de dados de outro titular em aparelho compartilhado e de coincidência de horários. Conferir titular, origem e horários antes de interpretar o resumo. Reavaliar antes de ampliar público, fontes, retenção ou compartilhamento.

- 22/12/2026 — Perfil físico opcional conforme mensagem 05, seções 4.1 e 4.2. A idade é atualizada manualmente. Risco residual de exposição em sessão desbloqueada. Reavaliar antes de sincronizar, criar histórico ou compartilhar com profissionais.

- 0.5.0 — Revisão de migração por UID, backup, isolamento das sessões, distribuição interna e auditoria de vínculos. Referência na mensagem 05, seções 5, 10, 12 e 13.

- 21/12/2026 — Incorporação da conversa ao plano e aos dois perfis da Íris. A revisão passa a distinguir correções atuais de recomendações para uma eventual expansão. A mudança trata da documentação e das instruções de revisão.

- 21/12/2026 — Criação dos perfis e instruções de revisão. A mudança de governança acrescenta orientação para minimizar dados nos pareceres. O inventário e os riscos acima refletem a leitura inicial do app, com validação operacional pendente.

## Alimentação e seleção local do treino · 22/12/2026

Revisão de Íris, com referência às mensagens 01, 05 e 07 da conversa de origem. O módulo opcional combina treino, data e alimentação para organizar os planos pessoais e estimar nutrientes. Os usuários podem registrar ingredientes, pesos, receitas, preparo livre, compras e consumo. Tratar o conjunto como potencialmente sensível. Não registrar condições pessoais no texto do preparo.

- **Localização e fluxo** — Alimentacao.kt e AlimentacaoTela.kt usam ArquivosConta.alimentacao em noBackupFilesDir por conta. O módulo consulta a sessão e o calendário do treino sem sincronizar o diário, as compras ou a escolha local. Sem novas permissões ou inclusão destes campos em telemetria. O Crashlytics de release continua sujeito aos riscos descritos no inventário. O catálogo alimentar é estático, independente do usuário.
- **Retenção** — Os dados alimentares ficam no aparelho após sair da conta, até a exclusão em Alimentação → Hoje → Dados, exclusão e fonte nutricional, a limpeza dos dados ou a desinstalação. A exclusão remove também o arquivo temporário. Uma escolha de treino legível para hoje é preservada e pode ser removida em Início → Treino de hoje enquanto o seletor estiver disponível. Uma leitura inválida preserva o arquivo até que a pessoa confirme a exclusão. O app não recupera esses dados em outro aparelho.
- **Riscos** — Exposição em dispositivo desbloqueado ou comprometido, inferências sobre saúde e perda local. Horários, calorias e situação do registro aparecem em Hoje durante a sessão desbloqueada. A separação por conta e a área privada reduzem o risco de acesso cruzado. O hash do identificador não cifra o conteúdo. Risco residual moderado. Confirmar o fluxo em aparelho antes de distribuir, incluindo uso após troca de conta. Reavaliar retenção, avisos externos, bases legais e necessidade de relatório de impacto antes de expansão ou sincronização.

### Plano diário particular · 22/12/2026

O titular autorizou a inclusão do plano completo na conta do Firebase, separadamente do diário local. Refeições, quantidades, valores declarados e orientação de água ficam em documento de plano com leitura individual pelo dono verificado e ativo. As anotações de saúde têm documento próprio e só são exibidas após leitura online autorizada. O aplicativo confere o identificador do titular antes e depois da leitura. Administradores de infraestrutura com acesso privilegiado ainda podem ler os documentos. Sem permissão nova no Android ou ampliação de regras.

Risco alto em caso de vínculo incorreto. Conferir titular, vínculo recíproco e documento na gravação e releitura. As regras do cliente negam listagem e acesso de outras contas. A tabela de horários ajustados e as cópias das refeições confirmadas ficam na área local por conta, sem notas. O SDK do Firestore pode armazenar documentos no cache privado do dispositivo. A leitura de refeições em cache pode preceder a constatação de uma revogação offline. Excluir o diário não limpa esse cache nem os documentos remotos. O plano permanece no Firebase até remoção administrativa solicitada pelo titular. Para retirar os dados do dispositivo, limpar os dados do app também remove o diário. Reavaliar acesso e retenção antes de qualquer expansão. Testes somente com perfis fictícios.

## Partes e marcações do registro de treino · 23/12/2026

- **O que muda** — A sessão passa a guardar pesos e repetições de drops, pausas e blocos, e a marcação opcional por série para o próximo treino. Mesma finalidade, titular, destino (estado local e usuarios/{uid}) e retenção das cargas e repetições. Sem novo destinatário, permissão ou telemetria.
- **Regras** — sessaoValida aceita `partes` e `ajustes` como mapas opcionais. Sem ampliação de quem lê ou escreve.
- **Exclusão** — Desmarcar uma série ou apagar o treino remove os dois campos junto.
- **Risco** — Baixo e incremental. O resumo que o titular compartilha com o treinador passa a incluir as partes.
- **Revisão** — Feita pela sessão principal seguindo este roteiro. Sem revisão independente de Íris nesta entrega.
