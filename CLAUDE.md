@AGENTS.md

## Movê no Claude Code

Siga o padrão de prévias de interface de AGENTS.md. Prefira Visualize quando disponível. Sem acesso à ferramenta, use uma prévia interativa local com dados fictícios, sem enviar conteúdo a serviços externos.

Use os perfis do projeto em `.claude/agents/` em primeiro plano via Agent. Confira versão, perfis, ferramentas e políticas efetivas. O Coala adotou 2.1.217 como versão mínima para sua configuração de concorrência. Respeite serialização do cliente e evite fork e delegação aninhada.

Coordene com Sonnet. Selecione Haiku apenas para tarefas simples e delimitadas. Declare modelo e esforço em todos os perfis regulares para não herdar escolhas implícitas; mantenha Opus somente no perfil `advisor`, sem histórico herdado ou ferramentas. Para mensagens, atualizações e respostas finais, identifique primeiro o agente, o modelo efetivo e o esforço, nessa ordem, com base nos metadados da execução; diferencie executor e revisor quando ambos atuarem. Não infira o efetivo por alias ou configuração; se não confirmado, declare isso. Ao iniciar ou trocar agente/modelo, informe cada agente ativo. Confira as evidências e retome com o executor atual. Esse fluxo funciona sem ativar `/advisor` ou `advisorModel`. Evite consultas duplicadas. Registre a versão resolvida se informada. Confira o isolamento antes de atribuir uma revisão independente.
