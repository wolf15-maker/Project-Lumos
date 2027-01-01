# Política de desempenho Rust — 006/007/008/012

Código isolado da política de desempenho que integra a candidata de teste Rust012. Os quatro arquivos Rust e os manifestos Cargo são preservados da candidata compilada no dispositivo do desenvolvedor; não foram alterados os valores ou algoritmos. Este diretório não contém o host, o jogo, assets, driver, dependências binárias ou APK.

## Conteúdo

- `src/policy006.rs`: controle de admissão de trabalho especulativo sob pressão.
- `src/lib.rs`: política 007 de memória e atraso sustentado.
- `src/cpu008.rs`: experimento conservador A-B-A para afinidade de uma thread do próprio processo, somente no Android; exige telemetria e host compatíveis, respeita os controles manuais e não desativa proteções térmicas.
- `src/profile012.rs`: sete defaults de inicialização; configurações explícitas têm prioridade.
- `include/lumos_policy.h`: declarações C correspondentes às exportações existentes.

## Teste da política isolada

Com Rust/Cargo instalado (sem dependências de crates externas):

```sh
cargo test --locked --offline
cargo build --release --locked --offline
```

Em um ambiente Android ARM64 com target Rust, linker Android compatível e bibliotecas de sistema:

```sh
cargo build --release --locked --offline --target aarch64-linux-android
```

A biblioteca tem nome técnico `liblumos007_policy.so`; a API 007 continua em 0x00070001. A compilação acima não produz um APK. No Android, o host precisa chamar a função de inicialização da ABI depois dos overrides e antes de iniciar suas threads. A política 008 depende de telemetria e símbolos compatíveis do host, e não substitui o motor Vulkan. O SDK/NDK, o código completo do host e os respectivos componentes devem ser obtidos de uma base autorizada.

## Limites

A compilação, a assinatura e os defaults Android foram registrados no relatório da candidata anterior no dispositivo; não houve nova compilação Android nesta publicação isolada. O cabeçalho C foi validado quanto ao layout. Não constitui um teste de FPS, um jogo nem um APK autônomo. Não há garantia de melhora em todos os aparelhos.

Os termos aplicáveis ao código original deverão ser definidos pelo titular antes de uma distribuição licenciada completa; este README não concede direitos sobre terceiros. Não publicar binários ou ativos não autorizados. O nome definitivo do APK permanece reservado para a publicação efetiva.
