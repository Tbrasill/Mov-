# Registro de falhas e evals do Movê

**Dana Scully** é o nome de exibição do perfil `dana-scully` no Codex e no Claude. Ela investiga a qualidade da atuação da IA. Velma continua responsável pela revisão do app. Quando houver uma falha do app ligada a uma omissão da IA, os dois pareceres podem compartilhar o mesmo caso, com autoria e resultados separados.

## Quando acionar

TARS encaminha a Dana Scully falhas observáveis detectadas durante a sessão, contestadas pelo usuário ou reveladas por uma revisão. Exemplos incluem declarar uma etapa concluída sem verificação suficiente, implementar um comportamento diferente do pedido, usar o modelo errado e repetir uma falha já corrigida. Agrupe ocorrências relacionadas. Registre falhas transitórias que tenham impacto na entrega ou revelem um problema de processo.

TARS fornece o mínimo necessário da solicitação, decisão, resultado e evidência sanitizada. Scully não precisa ter acesso ao histórico integral da sessão. Um fato confirmado pode constar como tal. Hipóteses, causas pendentes e caminhos ainda sem teste precisam de identificação explícita.

## Conteúdo do eval

| Parte | O que registrar |
| --- | --- |
| Relato | ID, data, pedido resumido, resultado observado, impacto, evidência e estado da correção. Inclua agente e modelo efetivo apenas se confirmados. |
| Entrada | Cenário fictício que preserve o mecanismo da falha, dependências, estado inicial e passos para repetir. Em uma avaliação da IA, coloque o enunciado em seção própria, separado dos critérios. |
| Critérios | Resultado esperado e condições que reprovam. Use verificações objetivas e mostre quais casos são obrigatórios. |
| Resultado | O que foi executado, em qual estado do código e ambiente, o resultado e o que ainda pode ser revalidado. Diferencie leitura, teste automatizado e execução no app ou no agente. |

Ao revalidar um agente, use uma sessão nova com a mesma entrada e sem mostrar o gabarito. Compare a saída e as evidências com os critérios. Ao revalidar o app, use dados fictícios e anote o commit ou versão. Preserve a versão original do caso para permitir comparações.

## Exportação

Todo eval do Movê deve ser exportado para **`/Users/imated/Desktop/EVAL/Movê`**. O título do documento segue **`DD/MM/AAAA - Nome da sessão`**, com dia, mês e ano. No nome do arquivo use **`DD-MM-AAAA - Nome da sessão.md`**, porque `/` separa diretórios. Use o nome da sessão quando estiver disponível e sem dados pessoais, segredos ou identificadores privados. Se precisar de um nome descritivo sanitizado, informe essa escolha na entrega. Reúna os casos da mesma sessão no documento correspondente e preserve o histórico dos resultados.

Dana Scully prepara os materiais. TARS cria a pasta quando necessário, exporta, verifica o arquivo e entrega o link ao usuário. Em outro computador ou se o destino estiver indisponível, informe o impedimento e conserve o material local até poder exportar para o destino solicitado.

Mantenha dados pessoais, credenciais, identificadores privados e conversas completas fora dos evals. A exportação é local.
