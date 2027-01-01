# Lumos Rust013 Host Preview ARM64

**Compilação e empacotamento aprovados em 1 de janeiro de 2027.**

- [Build aprovado](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53102207116)
- [Artefato APK (ZIP)](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53102207116/artifacts/18386568207)
- Arquivo: `Lumos-Rust013-Host-Preview-ARM64.apk`
- Tamanho: 26.689.491 bytes
- SHA-256: `14db61f85205eb4db50a664fa1ebc31087c8d5d57108b5c22563c6801748359c`
- Commit: `68eadb6e65bdabdd5cc7752800ea40a6c06c7ac3`
- Pacote separado: `org.projectlumos.hostpreview.rust013`, Android 13+ ARM64
- 30 testes Rust aprovados; vínculo JNI e ELF ARM64, alinhamento de 16 KiB, assinatura v3 e allowlist de conteúdo aprovados.

Instale, abra e toque em **Executar teste Vulkan**. Copie o relatório. O APK contém motor e launcher reais e a política Rust, com catálogo sintético. O autoteste Vulkan foi executado com sucesso no POCO F6 (relato do proprietário, abaixo). O relatório indica se o Vulkan retornou sucesso e se a política recebeu telemetria de frame; não mede desempenho de jogo.

O APK não contém jogo, firmware, saves, chaves ou driver de terceiros. Avisos em `assets/legal`. Assinatura temporária de teste; não substitui o Lumos instalado. Artefato Actions com retenção de 14 dias, não é uma release jogável.

## Resultado no POCO F6 (relato do usuário, 1 de janeiro de 2027)

```text
LUMOS013_HOST_PREVIEW_PASS
VULKAN_SELFTEST_RC=0
RUST_STARTS=1
FRAMES_HOST=0
AMOSTRAS_RUST=5
AMOSTRAS_VALIDAS=0
PRUNE_CALLS=0
GATE_ESPECULATIVO_CALLS=0
POLITICA_COM_TELEMETRIA=NAO_OBSERVADA
PERFORMANCE_EM_JOGO=NAO_MEDIDA
JOGO_CARREGADO=NAO
```

**Interpretação:** o autoteste Vulkan do host retornou sucesso, o processo carregou a ponte Rust e a rotina iniciou. O autoteste não acionou o contador de frame da rota normal de renderização, o controle de descarte de imagens nem o gate especulativo. As cinco amostras não continham telemetria válida; nenhuma melhoria de desempenho em jogo foi demonstrada. Não confundir o PASS do autoteste com validação da política adaptativa em execução de um programa convidado.
