# Project Lumos Public — launcher independente (1.1.1-public.1)

Prévia Android ARM64 (API 33+) com o núcleo público compilado a partir de fontes. Identificador `org.projectlumos.publicedition`, separado de `org.projectlumos.android`; não altera nem acessa os saves da edição privada. Sem permissão de acesso geral ao armazenamento e sem permissão de rede.

## Funcionalidades

- Tela própria em português, importação de ZIP via seletor de arquivos Android para armazenamento exclusivo e separado da edição pública.
- Teste Vulkan independente de qualquer jogo: usa a função de autoteste do host, com shaders de teste do próprio upstream.
- Inicialização experimental do host genérico com uma pasta preparada pelo usuário, modo portátil e janela de até 1280×720. A resolução real depende do perfil.
- Controles virtuais (duas alavancas, direcional, botões de ação e ombro), suporte básico a controles HID físicos, FPS, saída e visualização do log.
- A execução ocorre em processo separado do launcher. Não há importação automática de NSPs, reescrita de binários, tradução de shaders, distribuição de conteúdo de jogos, seleção de drivers, Rust014 integrado ou dados específicos de qualquer título. Driver Vulkan do sistema.

## Um pacote local compatível

O usuário fornece **somente material próprio ou autorizado**, já preparado e compatível com a revisão upstream fixada em `public-core/manifest.json`. O pacote executa código nativo: não importe arquivos de procedência desconhecida. A estrutura do ZIP (sem pasta externa) é:

```
pack/
  profile.bin
  pack.tsv
  <módulos preparados>.patched.bin
  <tabelas e biblioteca de shaders correspondentes ao pack>
  profile.seed       # opcional
  profile.pairs      # opcional
  profile.programs   # opcional
romfs/
  <arquivos locais autorizados>
```

A importação é limitada a 32 GiB descompactados, 100 mil entradas e 32 componentes de caminho. Ela não substitui o pacote anterior em caso de erro. O importador não valida a compatibilidade dos módulos com o hardware: o host valida a estrutura e o esquema do perfil na execução. A preparação de cada pacote é externa ao launcher.

É possível usar primeiro **Executar teste Vulkan**, sem importar nada. Um build bem-sucedido não garante que o teste passe em cada driver/dispositivo.

## Build

Prepare e compile o núcleo seguindo [public-core/README.md](../public-core/README.md). Requisitos adicionais: JDK (17 ou posterior), SDK Android plataforma 35 e build-tools 35.0.0, NDK r28c de Linux x86_64. Na raiz do repositório:

```sh
bash public-launcher/build.sh lumos-public-source lumos-public-build "$ANDROID_NDK_HOME" public-apk-build
```

O script testa o importador com ZIPs sintéticos, compila e liga a ponte JNI em AArch64, verifica dependências, compila o launcher, empacota somente o núcleo, ponte, libc++ e avisos de licença, alinha a 16 KiB e assina com uma chave temporária de desenvolvimento. A chave não é distribuída. Novos APKs assinados por chaves diferentes não atualizam automaticamente esta prévia; não desinstale a edição privada.

O APK é experimental, não uma release estável. Testes reais no dispositivo são necessários, especialmente tempo de quadro, estabilidade, salvamento e compatibilidade do pacote. Código do launcher MIT; componentes upstream retêm as próprias licenças e avisos. O APK inclui a indicação do commit exato para obter as fontes correspondentes.
