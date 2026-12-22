# Entrega e recuperação do Movê

## Preparação

Use um checkout isolado do PR. Neste repositório, instale os hooks versionados com `git config --local core.hooksPath .githooks` após conferir hooks existentes. Eles verificam o índice e rejeitam push direto a main e production. O plano privado atual do GitHub limita a proteção remota. Ao dispor do recurso, exija PR, o check verificar do workflow Verificar Movê, branches atualizadas e bloqueio de force push e exclusão.

Faça commits por responsabilidade e registre no PR os fluxos afetados, a revisão de privacidade, as verificações e a recuperação. O comando direto “arrocha o buriti” autoriza a entrega completa do escopo definido, incluindo correções, integração, promoção e conferência. Mantenha decisões de negócio, novas permissões e custos fora dessa autorização.

## Verificação e promoção

1. Use SDK 36, JDK 17 para o app ou JDK 21 para executar também o emulador, Node 22, Firebase CLI 15.15.0 e Python 3. O Android usa o Gradle Wrapper verificado. Ao mudar dependências, regenere o arquivo de versões com `./gradlew :app:dependencies --configuration releaseRuntimeClasspath --write-locks` e revise o diff.
2. Confira `python3 tools/verificar_repo.py`, `python3 tools/auditar_dependencias.py`, `python3 -m unittest discover -s tests/release`, `firebase emulators:exec --project demo-move --only firestore 'python3 tests/firestore/test_rules.py'` e `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease -PassinaturaExterna`. O CI usa release sem assinatura. A auditoria envia apenas coordenadas públicas Maven ao OSV.
3. Integre o PR em main após verificar os checks do SHA revisado. Promova por PR de main para production, conferindo igualdade das árvores Git e o resultado do CI da promoção. Se main avançar, confira de novo o escopo antes de promover. Acompanhe com `gh pr checks NUMERO --watch --interval 30`.
4. Antes da distribuição interna, confirme a autorização e a conta pessoal. Em checkout limpo de production, rode `python3 tools/conferir_acesso.py` e `python3 tools/publicar.py --validar`. Confira o aumento de versionCode, a versão, o pacote, o certificado em config/apk-cert.sha256 e a integridade do APK. Preserve a chave privada fora do Git. A instalação atual depende do certificado pessoal de desenvolvimento. Para lojas, separe o canal, remova os assets pessoais e use chave de distribuição própria com plano de migração testado.
5. Execute `python3 tools/publicar.py --base-regras SHA_ANTERIOR` com o commit que contém as regras ativas. O publicador verifica o HEAD remoto de production, adquire uma trava, envia e relê os blocos, confere a base das regras e atualiza o manifesto e o histórico em uma transação. A operação de regras é separada. Preserve compatibilidade com o cliente anterior. Confira o registro em publicacoes, o commit, o SHA-256 e a versão ativa. Para rever uma execução interrompida, use `python3 tools/publicar.py --conferir`.
6. Registre no fechamento a atualização observada no aparelho quando disponível. Confira autenticação, bloqueio, plano, histórico, gravação offline, reconexão e backup. Identifique as etapas pendentes. Mantenha URLs de PR, resultados e versão sem dados pessoais.

## Interrupção e recuperação

- Em divergência de chave, base, versão, regras, árvore ou integridade, interrompa e identifique a origem. Se o processo cair, confirme que terminou antes de usar `--retomar-trava UPDATE_TIME`.
- Após falha entre regras e manifesto, confira a versão e as regras ativas. Se as regras novas forem compatíveis e o manifesto continuar antigo, retome pelo mesmo commit. Se houver regressão, promova correção revisada a partir da base realmente ativa. Confirme o estado remoto antes de qualquer repetição.
- Use `python3 tools/publicar.py --recuperar CODIGO` para conferir e recuperar um APK retido em app/build. Para aparelhos já atualizados, publique correção com versionCode maior, assinatura compatível e armazenamento por UID. Recupere a funcionalidade anterior preservando a migração e as cópias locais.
- A cada publicação, reveja o espaço ocupado e a necessidade das versões retidas e partes órfãs. Preserve a versão ativa e uma anterior validada. Registre a decisão de descarte antes de apagar qualquer dado.
