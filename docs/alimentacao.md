# Alimentação no Movê

Implementação Android da proposta local de 132be8a, adaptada às decisões posteriores. O plano diário da conta é lido do Firebase. Os demais planos começam vazios. Os dois atalhos aparecem entre a faixa da semana e o próximo treino. Os desenhos vetoriais são os dos pacotes de navegação, alimentação e treino fornecidos para o Movê.

## Usar no dia a dia

1. Em **Alimentação → Hoje → Meus planos**, selecione a ficha ou Descanso e uma refeição. Busque os alimentos, informe o peso comestível em gramas e salve. Cada treino é identificado pela letra da ficha. Confira o vínculo se uma ficha for substituída mantendo a letra.
2. Em **Receitas**, registre os ingredientes, o peso pronto, o número de porções e o preparo em passos. Escolha **Usar no plano**, ajuste a quantidade e toque na refeição desejada. A receita é copiada para o plano. Edições posteriores preservam o que já foi planejado ou consumido.
3. Em **Guia**, consulte as dietas e seus totais diários. Toque para ver a composição de cada refeição. O Guia é somente leitura.
4. Em **Hoje → Ver refeições**, confirme, ajuste ou desfaça o registro. Uma refeição sem plano também pode ser registrada. O resumo soma apenas o consumo do dia. Depois de uma troca de dieta, as refeições já registradas continuam com a composição original.
5. Em **Compras**, marque ingredientes das refeições pendentes de hoje. As quantidades são proporcionais ao peso da receita utilizado. A lista distingue estados de preparo. O peso de um alimento cozido não representa o peso cru a comprar.

Altere o treino ou marque descanso em **Início → Treino de hoje**. Use **Remover escolha de hoje** nesse atalho para voltar ao que estava previsto pelo calendário ou pela ficha. A escolha é local, dura um dia e preserva a sequência do microciclo, o calendário sincronizado e as refeições já registradas. **Alimentação → Hoje** só consulta o treino do dia para mostrar o plano correspondente. Apagar os dados alimentares preserva a escolha de treino válida para hoje, quando disponível.

Se houver um treino em andamento ou concluído na data, o atalho da tela inicial dá acesso à sessão ou ao registro. A dieta usa a sessão ativa de hoje, depois a última concluída hoje, a escolha local do dia, o motivo Descanso no calendário e, por fim, a próxima ficha sugerida. Um treino lançado para outra data não conta como sessão de hoje. Se houver somente um plano diário da conta, ele vale para toda a ficha e para o descanso. Um plano específico de treino ou descanso tem prioridade no dia correspondente.

## Origem e limites

NEPA/UNICAMP. Tabela brasileira de composição de alimentos – TACO. 4ª edição revisada e ampliada. Campinas, 2011. [Publicação](https://nepa.unicamp.br/publicacoes/) e [planilha oficial](https://www.nepa.unicamp.br/wp-content/uploads/sites/27/2023/10/Taco-4a-Edicao.xlsx).

O arquivo local app/src/main/assets/taco.tsv contém os 597 códigos da primeira folha. Colunas A, B, D, F, I, G, J, L, Q, M, S, R e AC por 100 g. A descrição do código 540, truncada na planilha, foi conferida como Feijoada no [PDF oficial](https://nepa.unicamp.br/wp-content/uploads/sites/27/2023/10/taco_4_edicao_ampliada_e_revisada.pdf). Cada cálculo preserva os valores numéricos sem arredondamento intermediário. Traços são identificados. Campos sem valor numérico não viram zero. Subtotais incompletos recebem asterisco.

Para uma receita, cada ingrediente é multiplicado pela fração entre peso servido e peso pronto antes da soma. A estimativa não corrige perdas de nutrientes no cozimento. Não há prescrição, inferência de metas, importação por câmera ou código de barras.

## Conferência no aparelho

Em modo offline após autenticar, criar um plano de treino e um de descanso. Registrar uma porção, mudar de treino, conferir histórico do dia e compras, encerrar e reabrir. Conferir campos decimais com vírgula, fonte ampliada, troca de conta, exclusão e retorno ao aplicativo. Os testes locais de domínio e persistência estão em AlimentacaoTest.

### Evidência local de 22/12/2026

Em um aplicativo de teste isolado no emulador Android 15, com os componentes do módulo e uma ficha fictícia, a busca por banana-prata permitiu montar um almoço com 100 g. O Guia exibiu 98,25 kcal e a composição nutricional. O registro feito em Hoje manteve os mesmos valores ao mudar para descanso e após encerrar o processo e reabrir. O teste não cobriu autenticação real, sincronização ou instalação em telefone pessoal.

## Plano diário fornecido pelo titular

A dieta de todos os dias vale para treino e descanso. Um plano local por ficha ou descanso tem prioridade enquanto contiver refeições. O Guia mantém a consulta do plano geral e da distribuição de energia por refeição. Hoje → Ver refeições permite ajustar os horários no aparelho. A confirmação de uma refeição inteira usa os totais fornecidos, sem estimar pesos para itens informados em unidades ou mililitros. A representação interna usa uma fração de 100% para esse registro fechado. O aplicativo não mostra esse fator como peso. Para substituir a refeição, escolha Comi diferente e registre os alimentos reais. Nutrientes ausentes são sinalizados. Compras conserva unidades diferentes.

Suplementação e medicação são anotações do titular consultadas separadamente, online, sem agendamento, indicação clínica ou inclusão nos cálculos. Os dados reais não são distribuídos no código, nos testes ou no APK.
