# Guia de design do Movê

Este guia reúne a identidade do Movê, os padrões de tela e os caminhos de ida e volta. Ele vale para prévias, implementação Android e revisão. Use [Visualize](../AGENTS.md#prévias-de-interface) para apresentar mudanças amplas com dados fictícios. Registre quando uma tela está em prévia aprovada, implementada ou validada no aparelho.

## Identidade visual

- **Marca.** Use a arte [logo_move.png](../app/src/main/res/drawable-nodpi/logo_move.png) e a composição `LogoMove`. Mantenha o desenho, o alinhamento e as proporções da marca. O ponto final laranja fica ao lado do logo, na base. A versão do lançador deve ficar centralizada na área segura do ícone Android.
- **Cores.** Use o tema Material 3 e os componentes existentes. O fundo quente do app é `#FBF4E8`, as superfícies `#FFFCF6` e `#F1E4CE`, o texto principal `#1E1712` e o laranja da marca `#F2640A`. A ficha em destaque de Início usa carvão `#252422` e ação laranja `#FF782F`. O pêssego `#FFE9DE` identifica Alimentação e seleções desse módulo. Confira o contraste em cada par de texto e fundo. Use texto ou ícone junto com cor para comunicar seleção, conclusão, alerta e erro.
- **Hierarquia.** Comece pelo título e pela tarefa principal da tela. Dê destaque à ação mais provável. Prefira listas quando as informações são da mesma natureza. Use cartões para agrupar dados ou oferecer um atalho com destino próprio. Reaproveite os títulos, raios, espaçamentos e componentes do módulo antes de criar variantes.
- **Ícones e miniaturas.** Reuse os vetores `move_*` em `res/drawable`. Ícones de navegação têm rótulo ou descrição acessível. Os ícones de refeição e treino acompanham o texto. Miniaturas de exercícios ou atalhos ajudam a reconhecer o destino. Tenha alternativa textual se a imagem não estiver disponível.
- **Controles.** Trate toda a linha clicável como alvo de toque, com 48 dp de referência. Use setas à direita e centralizadas, com espaço entre seta e texto. Setas de expansão apontam para baixo. Setas de avanço apontam na direção da leitura. Botões, opções selecionadas e foco precisam ser reconhecíveis com e sem TalkBack.
- **Texto e estados.** Use português do Brasil, verbos claros, datas e unidades próximas dos valores. Confira texto ampliado, telas estreitas, rotação e baixa conectividade. Mostre estados de carregamento, vazio, erro e falta de permissão quando aplicáveis. Mantenha a saída acessível e explique o próximo passo.

## Organização das telas

| Área | Decisão de design |
| --- | --- |
| Início | Faixa da semana logo abaixo do cabeçalho, atalhos com ícones, destaque do próximo treino e cardio quando disponível. O resumo do microciclo fica nas telas de treino. Mantenha os demais indicadores do relógio em Evolução. Identifique se o atalho do dia troca o treino, retoma a sessão ou abre o registro. Quando a escolha manual difere da sugestão da ficha, o cartão indica **Treino escolhido para hoje**. |
| Treino | Ficha, sessão ativa e registro concluído são etapas distintas. A ficha e a sessão exibem o resumo do microciclo. Mostre letra e nome da ficha, estado do treino e ação adequada. Fechar a tela preserva a sessão. Finalizar ou descartar requer ação explícita. |
| Evolução | Organize em abas. O detalhe do exercício mantém o histórico de cargas com as datas. Mostre indicadores do relógio apenas quando a categoria correspondente estiver ativada. |
| Perfil | Nome, nascimento, peso e altura ficam em Dados pessoais. Em Integrações, liste por tipo de dispositivo, como relógio e balança. Na lista de um tipo, destaque o conectado acima das demais opções. A seleção abre a configuração do dispositivo. Categorias como sono e frequência cardíaca são opcionais. |
| Alimentação | **Hoje** é o diário. **Guia** é a consulta dos planos, quantidades e nutrientes. **Receitas** e **Compras** têm espaços próprios na barra inferior. A escolha do treino só é alterada no Início. Hoje exibe o treino e usa o plano correspondente. O plano específico vale para seu treino ou descanso. O plano diário único cobre os demais dias. |

### Prévia aprovada de Alimentação

Em **Hoje**, use o cabeçalho com data e identificação do treino, cartão escuro com calorias consumidas frente ao previsto e lista cronológica. Destaque a próxima refeição pendente. O treino exibido é informativo. Todas as fichas válidas e a opção de descanso ficam no atalho **Início → Treino de hoje**.

No **Guia**, mostre os planos como opções de consulta, com total diário e número de refeições. Ao abrir um plano, mostre energia, macros, micros disponíveis e cardápio. Cada refeição detalha os alimentos e suas quantidades. As ações de marcar, ajustar ou desfazer consumo pertencem ao diário.

O redesenho aprovado em prévia foi implementado no Compose para Hoje, a biblioteca do Guia e os detalhes. O Android usa a quantidade de refeições e os horários fornecidos pelo plano ou pelo diário. O plano da conta pode informar energia e macros sem informar micros. Os planos locais calculam nutrientes a partir dos itens disponíveis no catálogo.

### Registro do treino

Prévia aprovada em 23/12/2026 e implementada no Compose. Conferida em emulador, 360 dp, com dados fictícios. Ainda não validada em aparelho físico.

- Três blocos recolhidos: **Alongamento, mobilidade e abdômen**, **Treino** e **Cardio**. O cronômetro segue no botão flutuante e na barra do rodapé. Não há contagem automática. Tocar no tempo de descanso inicia o timer.
- Exercício fechado mostra ordem ou ✓, categoria, séries, repetições e técnica. Aberto, mostra séries e repetições, vídeo, técnica, observações, máquina e evolução.
- Uma série por vez, com cápsulas do que foi feito hoje ou da última vez. Em branco, repete o histórico. O app não calcula aumento de carga.
- Drop set, Rest-Pause, Muscle round e Método 3/7 registram partes, listadas abaixo das cápsulas.
- ↑ e ↓ só sinalizam o próximo treino. **=** aponta outra série.
- A Malu avisa a conclusão e o próximo exercício abre.
- Finalizar pede duas confirmações. A primeira lista o que falta.

## Navegação

A seta do cabeçalho e o gesto ou botão **Voltar** do Android usam o mesmo destino na mesma etapa. Registre a origem ao abrir um detalhe que tenha mais de uma entrada. Preserve a aba, o dia ou o mês e a ficha de origem quando eles definem o contexto da tarefa.

| Entrada | Avanço | Voltar |
| --- | --- | --- |
| Início, faixa da semana | Registro do treino tocado | Início |
| Ficha, Feito neste microciclo | Registro do treino da ficha | A mesma ficha |
| Calendário | Registro, início ou retomada de sessão | Calendário com o mês e o dia selecionados |
| Ficha | Sessão de treino | A mesma ficha, com sessão acessível para retomada |
| Ficha, sessão ou Evolução | Histórico do exercício | O ponto de entrada, inclusive a sessão se ela estiver em andamento |
| Resumo com botão de orientações | Orientações contextuais | A tela que abriu as orientações |
| Hoje, refeição pendente ou registrada | Editor para registrar, atualizar ou desfazer o consumo | Hoje, com o dia e a ficha selecionada |
| Hoje, Refeição avulsa e horários | Todas as faixas → editor de consumo ou seletor de horário | Lista do dia → Hoje. Fechar o seletor mantém a lista |
| Hoje, Ver plano do dia | Plano previsto → refeição em consulta | Plano previsto → Hoje |
| Guia | Biblioteca → plano → refeição em consulta | Plano aberto → biblioteca do Guia |
| Receitas | Preparo → editor ou Usar no plano | A mesma receita. Ao aplicar, o plano atualizado pode abrir e ainda volta ao preparo |
| Perfil | Dados pessoais, configurações ou integrações → dispositivo | Cada etapa da pilha de Perfil. Perfil retorna ao Início |
| Evolução, integração ativada | Detalhe do indicador do relógio | Lista de indicadores |

**Abas principais.** A barra inferior abre o destino principal escolhido. No destino principal do app, Voltar leva ao Início. Dentro de Alimentação, Guia, Receitas e Compras voltam para Hoje. Hoje volta para Início. Ao alternar abas, feche o detalhe anterior e mantenha o destino selecionado visível.

**Modais e saídas.** Feche diálogos, vídeo, seletores e camadas do sistema antes de voltar da tela. Cancelar retoma a tarefa anterior. Ao salvar, aplique o destino definido para a conclusão e preserve a origem da etapa seguinte. Escolher sair da conta, apagar dados ou finalizar treino exige a ação correspondente. Finalizar o treino abre o Início com a próxima sugestão. Voltar de um treino aberto preserva a sessão e retorna à sua origem.

## Verificação por implementação

1. Mapeie cada entrada afetada, destino do avanço e destino do retorno. Inclua atalhos, abas, links internos e integrações quando alcançarem a mesma tela.
2. Percorra o fluxo no app com dados fictícios. Teste a seta e o gesto ou botão do Android separadamente. Confira também cancelar, salvar e reabrir quando se aplicarem.
3. Verifique a preservação do contexto, como aba, data, ficha, receita ou sessão aberta. Confira os estados de carregamento, vazio, erro e permissão do sistema que possam afetar o percurso.
4. Registre origem → avanço → volta, o ambiente usado e o resultado. Diferencie leitura do código, teste automatizado, execução em emulador e validação em aparelho. Se os pontos afetados já estiverem cobertos para o mesmo código, reaproveite a evidência. Se uma mudança não alcançar nenhum fluxo, registre essa avaliação.
5. Edna define e confere os comportamentos de UI. Velma revisa avanço, retorno e regressões de forma independente. TARS consolida a evidência e registra qualquer caminho pendente antes da entrega.
