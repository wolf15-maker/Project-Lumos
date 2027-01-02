# Project Lumos

Projeto experimental para Android ARM64.

## Project Lumos Public 1.1.1 — APK reduzido (recomendado)

**[Baixar Project-Lumos-Public-1.1.1.apk e SHA256SUMS](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53252164215/artifacts/18446428119)** (ZIP; login no GitHub, retenção de 90 dias).

- Tamanho: 9817610 bytes (antes 109964730 bytes), redução de 91,1%.
- SHA-256: `1cde0e8c707b0bbbc360580ed093b291957828637d7c5eb1e09f428a8e668095`.
- [Validação aprovada](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53252164215): os segmentos de programa e bytes de todas as seções ELF alocadas das três bibliotecas são idênticos ao APK público anterior; manifesto, DEX e recursos originais preservados. Apenas símbolos internos de depuração/desnecessários removidos, nota de origem adicionada e APK alinhado e assinado novamente.
- A edição continua experimental e ainda não foi testada em execução num dispositivo. A nova assinatura temporária não atualiza a prévia pública anterior sem desinstalá-la; preserve seus dados antes. Não desinstale a edição privada.
- [Código de empacotamento](public-packaging/slim_apk.py); o APK anterior permanece disponível abaixo para comparação.

## Project Lumos Public 1.1.1 — APK experimental

**[Baixar o APK e SHA256SUMS (GitHub Actions)](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53251056702/artifacts/18446683008)** (ZIP, requer login no GitHub; artefato válido por 90 dias).

- APK: `Project-Lumos-Public-1.1.1.apk`, versão interna `1.1.1-public.1`, pacote separado `org.projectlumos.publicedition`.
- Tamanho: 109964730 bytes; SHA-256: `3baef952af18c0d89dd336fb34b9fcba781cb63f98b1b00ef1f298014ff840fc`.
- [Compilação aprovada](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53251056702): testes sintéticos do núcleo, importação, ABI/dependências, assinatura APK v3, alinhamento, verificação ZIP e do manifesto.
- [Código-fonte exato do APK](https://github.com/wolf15-maker/Project-Lumos/tree/aafe693df54e94fb52abcf72308e890d276cb4b4) e [documentação do launcher](public-launcher/README.md).
- Núcleo genérico, modo portátil de 720p, controles, importação de pacotes locais preparados e teste Vulkan. Nenhum jogo, perfil privado, driver de terceiros, save ou chave particular incluído.
- Prévia com assinatura temporária de desenvolvimento; não substitui o APK privado. Compatibilidade em jogos e estabilidade/FPS no dispositivo não validados. Não importa NSP automaticamente.
- A publicação permanente em Releases retornou HTTP 403 (permissão do GitHub Actions); o artefato verificado permanece disponível no link acima.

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
