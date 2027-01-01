# Rust013 — integração do host Android ARM64

O APK Rust013 Experimental testado pelo proprietário do projeto continua independente desta compilação. Nenhum APK, save, ROM, chave, shader de jogo ou cache do dispositivo é publicado por este fluxo.

## Integração genérica

- O C original em `public-build/lifecycle/` inicia e encerra uma única rotina de telemetria junto ao launcher JNI.
- O hook de frame indica progresso. A rotina consulta o FPS do host e MemAvailable no próprio processo aproximadamente a cada segundo.
- O ABI novo `lumos013_decision_abi=0x000d0001` não modifica o ambiente, não aplica perfil de inicialização e não altera afinidade. O ABI anterior permanece intacto.
- O orçamento de descarte de imagens é aplicado somente na ausência de um valor não negativo definido pelo host/usuário.
- A suspensão extra de compilação especulativa ocorre antes do gate original, não cancela jobs, não concede admissão por conta própria e só acontece no ramo especulativo já gated. O modo overlap explicitamente escolhido pelo host não é alterado.
- Pausa, telemetria inválida, protocolo inválido e amostra vencida retornam ao comportamento original. Cada publicação vale até 1,5 s; a janela de adiamento extra é limitada a seis segundos, com cooldown de 24 s na política Rust.
- Desativado por padrão. Em uma futura integração compatível, `LUMOS013_GENERIC=1` e `LUMOS013_TARGET_US=33333` habilitam o candidato para teste de 30 FPS. Isso não configura um limite de FPS. A política de pressão Rust013 atual foi calibrada apenas para esse período.

## Validação

O teste C local, compilado com `-Wall -Wextra -Werror`, passou. O workflow dedicado compila a integração contra a revisão pública fixada, usando catálogo sintético sem dados de jogos. O relatório do CI verifica as importações/exportações dos ELFs ARM64. O status do CI está em [Actions](https://github.com/wolf15-maker/Project-Lumos/actions/workflows/rust013-host-lifecycle.yml).

A integração não é o APK jogável já instalado no aparelho; não foi validada no POCO F6 nem medida em jogo. Os sete defaults do APK privado não são automaticamente copiados para a revisão pública diferente. A distribuição de um APK funcional exige origem e direitos de distribuição verificados, dependências completas e carga de conteúdo autorizada. O catálogo sintético não executa jogos.

### Resultado confirmado — CI ARM64

- [Execução 53100691159](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53100691159): sucesso.
- Commit testado: `ebf188f695134412fdc37c40b15f6e5b20014cf1`.
- Rust: **30 testes aprovados, 0 falhas**.
- Overlay e testes C: `LUMOS013_LIFECYCLE_OVERLAY_PASS`, `LUMOS013_LIFECYCLE_TEST_PASS`.
- Host: `LUMOS013_INTEGRATED_HOST_BUILD_PASS`.
- ELF ARM64 (alinhamento 16 KiB): `LUMOS013_LIFECYCLE_ELF_PASS`.
- Launcher vinculado: `LUMOS013_LAUNCHER_LINK_PASS`. O ELF do launcher importa start/stop do host; o ELF do host importa decision_abi/decision_step do Rust.
- Artefato: relatório de compilação e proveniência (não contém APK ou as bibliotecas compiladas).
- Existem avisos de compilação upstream e avisos de código não utilizado nos testes Rust de desktop; não são falhas de link. A execução em Android com o host integrado ainda não foi realizada.
