@AGENTS.md

## Movê no Claude Code

Siga o padrão de prévias de interface de AGENTS.md. Prefira Visualize quando disponível. Sem acesso à ferramenta, use uma prévia interativa local com dados fictícios, sem enviar conteúdo a serviços externos.

Aplique o [Guia de design do Movê](docs/design.md) em cada implementação. Confira os destinos de avanço e retorno dos fluxos afetados, as origens alternativas, a seta da tela e o Voltar do Android. Registre o contexto preservado e o nível de validação.

Use o perfil **Dana Scully** (`dana-scully`) para documentar falhas da IA e preparar testes de revalidação. O [guia de evals](docs/engineering/evals.md) define as evidências e a exportação de cada eval do Movê para `/Users/imated/Desktop/EVAL/Movê`, com o título **DD/MM/AAAA - Nome da sessão**.

Use os perfis do projeto em `.claude/agents/` em primeiro plano via Agent. Confira versão, perfis, ferramentas e políticas efetivas. O Coala adotou 2.1.217 como versão mínima para sua configuração de concorrência. Respeite serialização do cliente e evite fork e delegação aninhada.

Coordene com Sonnet. Selecione Haiku apenas para tarefas simples e delimitadas. Declare modelo e esforço em todos os perfis regulares para não herdar escolhas implícitas; mantenha Opus somente no perfil `advisor`, sem histórico herdado ou ferramentas. Em cada mensagem, atualização e resposta final, comece com uma linha por agente ativo: **agente · modelo efetivo · esforço** — ação específica, objeto e resultado ou pendência. Liste agentes individualmente mesmo com modelo igual; distinga executor de revisor. Quem concluiu não aparece como ativo. Não use rótulos genéricos. Exemplo: `TARS · Sonnet · esforço médio — executor: atualizou o perfil local; validação passou.` Use metadados da execução, sem inferir modelo efetivo pelo alias/configuração; se não confirmado, declare modelo e esforço não confirmados. Ao iniciar/trocar agente ou modelo, informe cada agente ativo com ação e estado. Confira as evidências e retome com o executor atual. Esse fluxo funciona sem ativar `/advisor` ou `advisorModel`. Evite consultas duplicadas. Registre a versão resolvida se informada. Confira o isolamento antes de atribuir uma revisão independente.
