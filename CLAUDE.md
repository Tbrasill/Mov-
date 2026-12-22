@AGENTS.md

## Movê no Claude Code

Siga o padrão de prévias de interface de AGENTS.md. Prefira Visualize quando disponível. Sem acesso à ferramenta, use uma prévia interativa local com dados fictícios, sem enviar conteúdo a serviços externos.

Use os perfis do projeto em `.claude/agents/` em primeiro plano via Agent. Confira versão, perfis, ferramentas e políticas efetivas. O Coala adotou 2.1.217 como versão mínima para sua configuração de concorrência. Respeite serialização do cliente e evite fork e delegação aninhada.

Coordene com Sonnet. Selecione Haiku para leituras delimitadas quando disponível. Ao encontrar os sinais de AGENTS.md, peça orientação pontual ao perfil local `advisor` com `opus`, sem histórico herdado ou ferramentas. Confira as evidências e retome com o executor atual. Esse fluxo funciona sem ativar `/advisor` ou `advisorModel`. Evite consultas duplicadas. Registre a versão resolvida se informada. A disponibilidade de Opus no seletor preserva a restrição por papel de AGENTS.md. Confira o isolamento antes de atribuir uma revisão independente.
