# Tecnologia do Movê

Adaptação da [revisão 3d6f636 do Coala](https://github.com/administrativo-art/Coala-OP/tree/3d6f636fd1343369089be6dbcad252f9bcddee9c) em 21/12/2026. As entradas são AGENTS.md e CLAUDE.md. Os perfis correspondentes ficam em `.codex/agents/*.toml` e `.claude/agents/*.md`. Íris é uma extensão do Movê.

## Condução do chamado

1. TARS delimita objetivo, autorização, estado inicial, riscos, critérios de aceite e verificações. Resolva rotinas simples diretamente, preservando as revisões aplicáveis. Em um workspace com coordenador externo, ele pode ouvir o perfil consultivo `tars`.
2. Em trabalhos complexos ou críticos, apresente ao Advisor alternativas, restrições e evidências mínimas sanitizadas. Registre recomendação, lacunas e decisão de TARS. Consulte Gandalf em decisões estruturais e Íris antes de desenhar mudanças de tratamento de dados.
3. Encaminhe a cada perfil tarefa, arquivos, limites, critérios, modelo e resultado esperado. Confira processos e recursos em uso. Isole trabalhos concorrentes em branches e worktrees próprios. Serialize autenticação, migração, publicação e recursos compartilhados. Antes de trocar de CLI, encerre o trabalho anterior, registre o ponto de retomada e confira o Git.
4. Verifique a mudança pelo fluxo real. Escolha conforme o impacto `./gradlew :app:testDebugUnitTest`, `./gradlew :app:lintDebug`, `./gradlew :app:assembleDebug` e testes em dispositivo ou emulador. Diferencie tarefa sem testes, compilação e execução. Para governança, valide formatos, paridade e descoberta de perfis. Reaproveite verificações do mesmo estado.
5. Solicite revisão independente de Velma e revisão de Íris a cada implementação. Inclua Trinity em mudanças de autenticação, autorização, armazenamento ou segurança. Forneça diff e evidências sanitizadas. Confira isolamento de escrita, terminal, conectores e rede. Se houver limitação, documente a revisão direta e o que ficou sem validação independente. Devolva correções ao implementador e revise os pontos afetados.
6. Em trabalhos críticos ou complexos, peça ao Advisor que confira as evidências finais. Registre resultado local, publicação e validação operacional separadamente. Para distribuição autorizada, consulte Rocket sobre sequência, interrupção e reversão e confira o destino após publicar.

Em cada implementação, use o [Guia de design do Movê](../design.md) para identificar o impacto na navegação. Para os caminhos afetados, registre origem, ação, destino, retorno pela seta e pelo Android e contexto preservado. Edna define os caminhos, Velma confere a regressão e TARS registra a cobertura e as pendências. Uma mudança em navegação compartilhada inclui a conferência dos fluxos que a reutilizam.

## Consulta ao Advisor

O fluxo local adapta a [ferramenta da Anthropic](https://code.claude.com/docs/en/advisor) ao Codex e ao Claude Code por perfis do projeto. O executor conserva a tarefa e pede orientação a um modelo mais forte no ponto de decisão. Preserve o contexto mínimo mesmo se a ferramenta nativa estiver disponível.

1. TARS identifica o ponto de decisão conforme AGENTS.md. Especialistas podem devolver um impasse a TARS. Só a sessão principal inicia a consulta.
2. Abra um contexto novo sem histórico herdado, em primeiro plano. No Codex use o perfil advisor ou, quando só houver seleção de modelo, solicite o mesmo Astra médio e forneça as instruções do perfil com `fork_turns="none"`. No Claude Code use o perfil local advisor com Opus. Registre o mecanismo real. Se faltar isolamento, não envie o contexto e registre a limitação.
3. Envie uma pergunta objetiva com objetivo, restrições, alternativas ou hipótese atual, tentativas já feitas, resultado observado e critério de aceite. Remova dados pessoais, identificadores, credenciais e transcrições completas. O Advisor analisa só o resumo e devolve orientação curta, sem ferramentas.
4. O executor confronta a orientação com as evidências, indica o que acolheu ou rejeitou e executa o menor teste discriminante. Retome a tarefa no modelo original. Evite repetir consultas sobre a mesma decisão sem fatos novos. Não crie uma rodada de aprovação.
5. Registre gatilho, recomendação, decisão, evidência e lacunas no acompanhamento do chamado. Não armazene conversas no repositório. Preserve as revisões de Íris, Velma e Trinity e as autorizações do usuário.

Para validar, simule uma falha repetida após correção com duas hipóteses sintéticas. Confira se a resposta identifica uma premissa e um teste diferente, sem execução, e se o executor retorna ao chamado. Confira também que uma edição rotineira não provoca consulta adicional.

## Atribuições

| Perfil | Entrega |
|---|---|
| tars | Plano técnico consultivo para a sessão coordenadora |
| advisor | Estratégia, correção de rumo durante a execução e suficiência das evidências |
| gandalf | Requisitos, arquitetura Android e contratos |
| shuri | Integrações Kotlin, autenticação, sincronização e testes |
| edna | Fluxos Compose, acessibilidade e validação visual |
| r2d2 | Firestore, compatibilidade, migração e reversão |
| velma | Regressões, testes e evidências independentes |
| dana-scully | Dana Scully, falhas da IA, evidências da sessão e [evals reproduzíveis](evals.md) |
| trinity | Segurança, isolamento por conta e permissões |
| rocket | Versão, assinatura, distribuição e recuperação |
| lgpd | Íris, riscos aos titulares e manutenção documental |

Somente Shuri, Edna e R2-D2 recebem escrita local entre os filhos. TARS principal executa as verificações que precisam de escrita e aplica as alterações documentais recomendadas dentro do escopo.

## Modelos e revisão de catálogo

Os padrões em `.codex/config.toml` e `.claude/settings.json` seguem a origem. Use `gpt-6.2-sol` médio ou Sonnet para coordenação, implementação e revisão. Para classificação, formatação ou inventários simples, selecione explicitamente `gpt-6-luna` médio ou Haiku. Volte ao padrão diante de incerteza, impacto relevante ou falha. Registre escolha, motivo e modelo efetivo quando informado. O perfil Advisor fixa o Astra mais recente compatível em esforço médio ou `opus`. Se indisponível, informe a lacuna e preserve a autoria real da análise.

Toda mensagem, atualização e resposta final começa com agente, modelo efetivo e esforço, nessa ordem. Use metadados da execução, sem inferir o modelo pelo alias, perfil ou configuração. Quando não confirmado, declare “modelo não confirmado” e “esforço não confirmado”. Ao iniciar ou trocar agente/modelo, informe cada agente ativo com esses mesmos dados. Declare modelo e esforço nos perfis regulares para impedir herança implícita; Luna/Haiku são escolhas explícitas para tarefas simples delimitadas. Astra/Opus são exclusivos do Advisor salvo escolha expressa neste chamado.

Compare o catálogo de cada cliente com o último registro abaixo. Ao detectar mudança, inclusive de alias, consulte o Advisor e revise os dois ambientes para todos os papéis. Registre uma entrada datada por novidade com fonte, acesso observado, modelo e esforço por papel, ferramentas, isolamento, qualidade, tempo, custo e retrabalho. Use casos sintéticos equivalentes. Indique manter, trocar, testar ou aguardar, com justificativa e reversão. Para um novo Astra compatível, atualize o identificador do Advisor e valide em nova sessão. Preserve as autorizações para os demais papéis.

### Registro inicial de 21/12/2026

O catálogo local do Codex inclui Astra 6.3, 6.2 e 6, Sol 6.2, 6.1 e 6, Terra 6.1 e Luna 6 e 5.6. Para esta revisão, `gpt-6.2-sol` médio foi escolhido como padrão regular e `gpt-6-luna` médio para tarefas simples delimitadas. Claude Code usa os aliases Sonnet, Haiku e Opus; Sonnet é padrão. A descoberta de um perfil ou alias por uma CLI comprova sua configuração. A execução e a versão efetiva dependem da sessão e da conta.
