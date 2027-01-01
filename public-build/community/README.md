# Project Lumos Rust013 Community R2 — v0.2 experimental ARM64

Android 13+ (ARM64, Vulkan). Package: org.projectlumos.community.rust013.r2.
Instalação separada: não substitui o Lumos privado nem a Community v0.1. A chave de teste desta edição é independente.

## Novidades
- Motor, launcher e política Rust013 compilados de fontes; sete ajustes padrão aprovados.
- Carregador de drivers Adreno compilado de fonte (libnxadreno, libhook_impl, libmain_hook).
- Turnip R2 opcional: toque em **Baixar e ativar Turnip R2**, somente em Adreno 6xx/7xx compatíveis. A distribuição original é baixada diretamente de StevenMXZ (2,7 MB); ZIP e ELF são verificados por SHA-256. O driver não é redistribuído dentro do APK. O app mostra se o ELF foi mapeado, não garante que o dispositivo o utilizou para renderizar. Execute o teste Vulkan; se falhar, volte ao driver do sistema.
- Controles virtuais multitoque com dois analógicos, ABXY, direcionais, L/R, ZL/ZR e +/−; opção de ocultar. Controle físico experimental.
- Importação de ZIP local autorizado, biblioteca, sessão Vulkan e telemetria FPS/Rust.

## Uso e limites
O APK não contém jogos, ROMs, chaves, firmware, perfis de títulos, shaders derivados de jogos ou dados de saves. Motor genérico com fixture sintética original de ID zero.
Importe somente um programa previamente preparado, compatível e autorizado. Estrutura: pack/pack.tsv, pack/profile.bin e romfs/; opcionalmente pack/profile.seed, pack/profile.pairs, pack/profile.programs. O aplicativo não converte ROMs nem prepara pacotes de títulos. Execute apenas arquivos confiáveis: programas importados podem conter código nativo e rodar com as permissões do app. Uma permissão INTERNET permite obter o R2; não há permissão de armazenamento amplo. Saves privados.
A edição pública permanece experimental: compilação e testes automatizados não confirmam execução real, desempenho, driver em uso ou compatibilidade dos controles em um celular. Não é idêntica ao APK privado.

## Origem e licenças
Contribuições originais: GPL-3.0-or-later. Avisos de terceiros preservados no APK (assets/legal) e no pacote de fontes correspondentes. Host upstream: 3b3805f29b14a73b9a6439ebe146bc70f9886d0b. O pacote de fontes e o APK são vinculados pelo commit e SHA256SUMS. Libadrenotools e liblinkernsbypass: avisos preservados do upstream.
Driver opcional, não incluído: https://github.com/StevenMXZ/Adreno-Tools-Drivers/releases/tag/v39
Projeto e fonte do driver: https://github.com/StevenMXZ/Adreno-Tools-Drivers ; upstream Mesa: https://gitlab.freedesktop.org/mesa/mesa
ZIP SHA-256: 8d30be022582d0c03b1918c019540491d00439e14e9e5e1359fe0bb19004f781
ELF SHA-256: 15a514625653432da27d61104a1ebbbaca22b3fb49012a07d355b805f2b8e9fc
