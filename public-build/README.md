# Distribuição pública — reconstrução independente

Estado em 31/12/2026: preparação; nenhum APK público foi produzido nesta etapa.

A candidata Rust013 local (29 testes aprovados) permanece a referência de desempenho. O [crate Rust integrado](../experiments/rust013/integrated/) está disponível neste repositório. Não se pretende redistribuir o APK existente nem reutilizar binários de procedência incompleta.

## Fonte-base proposta
- Projeto de compatibilidade genérico: [Banana Native](https://git.eden-emu.dev/Wick3dPhant0m/BananaNative), sucessor do endereço indicado nos avisos de licença da árvore recuperada.
- Referência inicial para avaliar uma reconstrução: [tag v0.3.54](https://git.eden-emu.dev/Wick3dPhant0m/BananaNative/releases/tag/v0.3.54), release estável de 28/11/2026 (commit apontado pelo link da tag: `41b24b42ee94b833e90d25be37cd73d75e5926d5`). Não é uma identificação da fonte exata do APK Lumos atual. A escolha definitiva dependerá da compatibilidade e da auditoria de fontes.
- A documentação do projeto-base declara o aplicativo Android combinado GPL-3.0-or-later, com componentes MIT e outras licenças. Conservar créditos e avisos; registrar as revisões e disponibilizar as fontes correspondentes efetivamente utilizadas.

## Pré-requisitos de compilação
A árvore parcial recuperada tem arquivos CMake do host e launcher, código Java e avisos. Faltam, nela, arquivos de configuração e wrapper Gradle, além da comprovação da etapa de empacotamento nativo. Não é base suficiente para uma compilação pública reproduzível.

1. Obter o código oficialmente disponibilizado, registrar commit completo e inventário, sem jogos, arquivos pessoais e segredos.
2. Selecionar exclusivamente fontes e dependências cuja redistribuição esteja autorizada, incluindo avisos de licença. Não reutilizar dados gráficos de jogos, shaders extraídos, firmware, chaves ou bibliotecas antigas de origem não comprovada.
3. Configurar um ambiente Android SDK/NDK compatível com a revisão selecionada; construir a base limpa e revisar todos os artefatos gerados.
4. Integrar o módulo Rust original preservando sua ABI onde for compatível; validar os 29 testes de política, a integração do host e a inicialização.
5. Validar assinatura, conteúdo e proveniência de cada artefato; testar num aplicativo separado sem alterar o APK de referência. Comparar rendimento e estabilidade antes de declarar equivalência.
6. Somente depois desses controles publicar instalador e fontes correspondentes, sem dados de jogos; manter um fluxo de atualização assinado e verificável.

**Sem APK público por enquanto.** O código Rust013 é público; a reconstrução e a compatibilidade ainda não foram comprovadas.

## Validação automatizada da política

A [execução CI #2](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53076742411) concluiu: 29 testes aprovados, compilação de `liblumos007_policy.so` para Android ARM64 com NDK r28c, validação ELF/ABI/alinhamento de 16 KiB e artefato enviado. SHA-256 **da biblioteca**: `2de8ce1dd031785dfb454ed919911fbc8399fc0caa560ee27c40c1c5720d666b`. A compilação de CI ainda não foi testada no aparelho e não gera um APK; o artefato tem retenção de 14 dias. O motor e o instalador funcional continuam pendentes.

## Pré-voo do motor 31/12/2026

O filtro de caminhos e conteúdo textual exclui a árvore de perfis por título, arquivos binários, recursos de jogos e mídia. Em v0.3.54 (`41b24b42ee94b833e90d25be37cd73d75e5926d5`), selecionou 1.573 fontes e excluiu 2.485 entradas; o CMake exige `GAME`/`NX_GAMES`, sem a opção genérica prevista. A [tentativa](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53077520574) parou de maneira intencional sem compilar um perfil de jogo.

A [Preview oficial r0.4.0-preview](https://git.eden-emu.dev/Wick3dPhant0m/BananaNative/releases/tag/r0.4.0-preview) (`3b3805f29b14a73b9a6439ebe146bc70f9886d0b`) usa um runtime compartilhado, mas sua configuração CMake ainda exige o catálogo `NX_GAMES` para o APK ou um `GAME` individual. A [tentativa Preview](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53077608845) filtrou 1.753 fontes, excluiu 3.433 entradas e parou antes da compilação pelo mesmo controle. O filtro aprovado é somente um controle técnico, não certificação de licença. Nenhuma biblioteca do motor ou APK foi publicada. Um perfil sintético original, para ensaio isolado sem jogos, é uma possibilidade de próxima validação; não substitui o catálogo funcional nem a integração Rust no launcher.


## Compilação de diagnóstico aprovada — 31/12/2026

A [execução #7](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53078733007) compilou o host ARM64 a partir da Preview fixada, com o perfil sintético original de identificador zero, sem perfis ou dados de jogos. O NDK 30.0.16248370 exigido pela revisão e as fontes mbedTLS 4.3.0 e nghttp2 1.71.0 foram verificados; as duas dependências externas têm versão e SHA-256 fixados no fluxo. O ELF resultante foi confirmado como AArch64. SHA-256 **do host de diagnóstico**: `67c30c79e99bf88072a1c23b47c498b55d76587dd70a44b8376cf13fad2071e4`. Somente relatórios são artefatos; o host não foi disponibilizado como binário.

O perfil de diagnóstico não é um catálogo utilizável para jogos e não prova compatibilidade, performance ou execução Android. A próxima etapa usa a [ponte C de diagnóstico](fixtures/rust013-host-probe.c), com dados sintéticos e ligação ARM64 à política Rust013 e ao host. A ponte não aplica configurações, não é o launcher de produção e não será distribuída como APK.

### Vínculo C/Rust013 com o host — aprovado

A [execução de integração](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53079269527) (segunda tentativa) passou em 29 testes Rust, ensaio C com simulação de FPS/pausa, compilação ARM64, vinculação dinâmica real de `liblumos013_host_probe.so` a `libnxhost.so` e `liblumos007_policy.so`, e alinhamento ELF de 16 KiB. Os símbolos `nxhost_fps`, `nxhost_paused`, `nxhost_env_changed`, `lumos007_abi` e `lumos007_step` foram encontrados na interface dinâmica. O primeiro download havia retornado HTTP 403; a segunda tentativa obteve a mesma revisão fixada, sem contornar a restrição.

A vinculação não ativa a política no launcher nem prova execução no Android. Para uma versão de teste do aplicativo ainda é preciso validar o ciclo de vida, a aplicação segura das recomendações, o empacotamento independente e a auditoria completa de licenças/conteúdo. Não há APK nem biblioteca de host publicada como artefato.
