# Tecnologia do Movê

Adaptação da [revisão 3d6f636 do Coala](https://github.com/administrativo-art/Coala-OP/tree/3d6f636fd1343369089be6dbcad252f9bcddee9c) em 21/12/2026. As entradas são AGENTS.md e CLAUDE.md. Os perfis correspondentes ficam em `.codex/agents/*.toml` e `.claude/agents/*.md`. Íris é uma extensão do Movê.

## Condução do chamado

1. TARS delimita objetivo, autorização, estado inicial, riscos, critérios de aceite e verificações. Resolva rotinas simples diretamente, preservando as revisões aplicáveis. Em um workspace com coordenador externo, ele pode ouvir o perfil consultivo `tars`.
2. Em trabalhos complexos ou críticos, apresente ao Advisor alternativas, restrições e evidências mínimas sanitizadas. Registre recomendação, lacunas e decisão de TARS. Consulte Gandalf em decisões estruturais e Íris antes de desenhar mudanças de tratamento de dados.
3. Encaminhe a cada perfil tarefa, arquivos, limites, critérios, modelo e resultado esperado. Confira processos e recursos em uso. Isole trabalhos concorrentes em branches e worktrees próprios. Serialize autenticação, migração, publicação e recursos compartilhados. Antes de trocar de CLI, encerre o trabalho anterior, registre o ponto de retomada e confira o Git.
4. Verifique a mudança pelo fluxo real. Escolha conforme o impacto `./gradlew :app:testDebugUnitTest`, `./gradlew :app:lintDebug`, `./gradlew :app:assembleDebug` e testes em dispositivo ou emulador. Diferencie tarefa sem testes, compilação e execução. Para governança, valide formatos, paridade e descoberta de perfis. Reaproveite verificações do mesmo estado.
5. Solicite revisão independente de Velma e revisão de Íris a cada implementação. Inclua Trinity em mudanças de autenticação, autorização, armazenamento ou segurança. Forneça diff e evidências sanitizadas. Confira isolamento de escrita, terminal, conectores e rede. Se houver limitação, documente a revisão direta e o que ficou sem validação independente. Devolva correções ao implementador e revise os pontos afetados.
6. Em trabalhos críticos ou complexos, peça ao Advisor que confira as evidências finais. Registre resultado local, publicação e validação operacional separadamente. Para distribuição autorizada, consulte Rocket sobre sequência, interrupção e reversão e confira o destino após publicar.

## Atribuições

| Perfil | Entrega |
|---|---|
| tars | Plano técnico consultivo para a sessão coordenadora |
| advisor | Estratégia, riscos, divergências e suficiência das evidências |
| gandalf | Requisitos, arquitetura Android e contratos |
| shuri | Integrações Kotlin, autenticação, sincronização e testes |
| edna | Fluxos Compose, acessibilidade e validação visual |
| r2d2 | Firestore, compatibilidade, migração e reversão |
| velma | Regressões, testes e evidências independentes |
| trinity | Segurança, isolamento por conta e permissões |
| rocket | Versão, assinatura, distribuição e recuperação |
| lgpd | Íris, riscos aos titulares e manutenção documental |

Somente Shuri, Edna e R2-D2 recebem escrita local entre os filhos. TARS principal executa as verificações que precisam de escrita e aplica as alterações documentais recomendadas dentro do escopo.

## Modelos e revisão de catálogo

Os padrões em `.codex/config.toml` e `.claude/settings.json` seguem a origem. Use `gpt-6-sol` médio ou Sonnet para coordenação, implementação e revisão. Para classificação, formatação ou inventários simples, use `gpt-6-luna` ou Haiku. Volte ao padrão diante de incerteza, impacto relevante ou falha. Registre escolha, motivo e modelo efetivo quando informado. O perfil Advisor fixa `gpt-6.3-astra` médio ou `opus`. Se indisponível, informe a lacuna e preserve a autoria real da análise.

Compare o catálogo de cada cliente com o último registro abaixo. Ao detectar mudança, inclusive de alias, consulte o Advisor e revise os dois ambientes para todos os papéis. Registre uma entrada datada por novidade com fonte, acesso observado, modelo e esforço por papel, ferramentas, isolamento, qualidade, tempo, custo e retrabalho. Use casos sintéticos equivalentes. Indique manter, trocar, testar ou aguardar, com justificativa e reversão. Para um novo Astra compatível, atualize o identificador do Advisor e valide em nova sessão. Preserve as autorizações para os demais papéis.

### Registro inicial de 21/12/2026

O catálogo local do Codex inclui Astra 6.3, 6.2 e 6, Sol 6.2, 6.1 e 6, Terra 6.1 e Luna 6 e 5.6. Mantidos os padrões do Coala, inclusive Sol 6 para os papéis regulares. Claude Code usa os aliases Sonnet, Haiku e Opus. A descoberta de um perfil ou alias por uma CLI comprova sua configuração. A execução e a versão efetiva dependem da sessão e da conta.
