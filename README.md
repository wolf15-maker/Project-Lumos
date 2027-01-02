# Project Lumos

Projeto experimental para Android ARM64.

## Project Lumos 1.1.1 — candidato de atualização

- Arquivo: `Project-Lumos-1.1.1.apk`
- Android ARM64; pacote `org.projectlumos.android`.
- Version name: 1.1.1; version code: 17.
- Tamanho: 53.074.508 bytes.
- SHA-256: `010b9a1c7367686948a40eaf80a1902ec373d9ee0c49fa73daadda49fcda5721`.
- Validação: integridade ZIP, assinatura APK v3 e digest de conteúdo conferidos. A atualização altera apenas versionName e versionCode no manifesto, além da assinatura regenerada; o motor e os demais arquivos não foram alterados.
- Desempenho e estabilidade desta versão não foram validados em execução.

**Estado da publicação:** registro público da versão candidata, sem disponibilização do APK. O aviso de licenças embutido no aplicativo identifica componentes GPL-3.0-or-later e exige o código-fonte completo correspondente para distribuição. A publicação do binário depende da conclusão dessa etapa e da verificação dos arquivos específicos de jogos. Nenhuma chave privada ou arquivo de jogo é publicado por este registro.

## Núcleo público 1.1.1 — código-fonte experimental

A [prévia pública do núcleo](public-core/README.md) contém um patch de sete arquivos sobre a revisão upstream fixada, o script de preparação/compilação do host Android ARM64 genérico e [testes sintéticos executados](public-core/TESTS.txt). As otimizações adaptativas de views Vulkan e a restrição NVN ao Switch original estão contempladas. A [compilação NDK do núcleo ARM64 passou](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53249774048). Não é um APK; a execução no dispositivo ainda precisa ser validada. O APK privado permanece inalterado.

## Host079 — referência de desempenho

O módulo original da GPU virtual adaptativa e os testes sintéticos do Host079 estão disponíveis em [optimizations/host079](optimizations/host079/README.md). A média observada em cenas pesadas foi 29,75 FPS no dispositivo de referência, sem garantia de estabilidade universal. Trata-se de código de otimização e documentação, não de uma release do APK completo. A edição Community permanece separada.

## Versão 1.0.5 — Cache256

A versão candidata 1.0.5 foi selecionada para encerrar o ciclo atual de desenvolvimento. O funcionamento independente do Termux foi verificado no dispositivo de teste. A estabilidade de 30 FPS em todas as áreas não está garantida.

O APK está preparado para publicação. A disponibilização pública do binário e do código-fonte correspondente permanece pendente da verificação das licenças e dos direitos de distribuição dos componentes incluídos. A release não deve ser considerada pública enquanto estiver em rascunho.

## Arquivos do usuário

O projeto não pretende distribuir arquivos de jogos, DLCs, chaves de assinatura privadas ou saves pessoais. Use somente arquivos que você tenha direito de utilizar.

## Créditos e licenças

Os avisos de direitos autorais, créditos e licenças dos componentes de terceiros deverão acompanhar a distribuição. Este README não substitui esses avisos nem concede uma licença sobre componentes de terceiros.
