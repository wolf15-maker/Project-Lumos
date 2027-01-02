# Project Lumos — núcleo público 1.1.1 (prévia de fonte)

Esta pasta prepara um núcleo Android ARM64 genérico, derivado do projeto open-source [peanuts-native](https://github.com/igawa6/peanuts-native), no commit `6eb10e52955e8094d7b47a8dd2baba91b656f46d`. É uma contribuição de código, não uma publicação do APK privado 1.1.1 nem um aplicativo instalável.

## O que foi recuperado

- Caminho Vulkan com histórico/caches, otimizações de texel buffers e arena adaptativa de 384 views por slot. O reaproveitamento exige aposentadoria da submissão no host e na GPU; o conteúdo do snapshot é recopiado quando necessário.
- Restrição ao Switch original no carregador e nas consultas NVN. A detecção rejeita a marca explícita de SDK Ounce, mas não equivale a uma emulação integral do hardware nem remove todo o código de suporte de segunda geração do upstream.
- Compatibilidade interna das chaves de shaders/pipelines: reconstrução conjunta de todos os arquivos afetados, não mistura de objetos de versões diferentes.
- Sete arquivos têm SHA-256 de entrada e saída, com os hashes Git dos originais confirmados contra o commit público.

A implementação do motor privado 1.1.1 **não é reproduzida byte a byte** por esta prévia. Mantivemos o código genérico de draw/loader/NVN e as mudanças necessárias para compatibilidade de shader. Não estão integrados aqui o launcher privado, sua política térmica, a biblioteca Rust (cujo código está em [optimizations/rust014](../optimizations/rust014)), a assinatura privada nem um driver Turnip pré-compilado. Não incluímos perfis/arquivos de jogos, jogos, mapas, imagens, saves, chaves ou APKs.

## Preparação e build

Use Linux com Git, Python 3 e compilador C. Para o build Android, instale CMake >= 3.22, Ninja e Android NDK r28c (28.2.13676358, ou versão compatível). Execute a partir da raiz do repositório Project-Lumos:

```sh
git clone https://github.com/igawa6/peanuts-native.git upstream
git -C upstream checkout --detach 6eb10e52955e8094d7b47a8dd2baba91b656f46d

python3 public-core/prepare.py prepare --source upstream --out lumos-public-source
python3 public-core/prepare.py test --source lumos-public-source

python3 public-core/prepare.py build --source lumos-public-source \
  --ndk "$ANDROID_NDK_HOME" --out lumos-public-build --jobs 4
```

O caminho do NDK deve ser configurado no seu ambiente. O script recusa fontes divergentes e diretórios existentes; ele não sobrescreve o checkout original nem instala aplicativos. Dependências upstream devem estar presentes na árvore original; o build não obtém binários de drivers externos. O alvo CMake é `nxhost`, com `NX_GENERIC_HOST=ON`, `NX_LSFG=OFF` e co-op externo desativado. O resultado esperado é `lumos-public-build/libnxhost.so`. Não é um APK nem executa por si só.

## Testes realizados

A aplicação do patch sobre os sete arquivos originais exatos passou. Os testes C locais emulam a interface de Vulkan para verificar a lógica do cache de views (não executam a GPU real), mais a equivalência NVN1 e o marcador SDK. Veja [TESTS.txt](TESTS.txt). A compilação com NDK r28c foi concluída no [GitHub Actions, execução 2](https://github.com/wolf15-maker/Project-Lumos/actions/runs/53249774048): `PUBLIC_CORE_BUILD_PASS`, SHA-256 do libnxhost.so `ed27ef396a9d0b97c26e1d1767fafd1f253a963679f74d1ef96a25ca3839fd5b`. O funcionamento em Android e o desempenho ainda não foram validados. Não distribua esta prévia como release estável.

## Licenças

O patch preserva a atribuição upstream; veja [LICENSE.upstream](LICENSE.upstream). As modificações genéricas e os testes desta prévia são disponibilizados sob MIT, mantendo os avisos do material correspondente. Os componentes upstream retêm suas próprias licenças, inclusive as do Android descritas em [android/NOTICE.md](https://github.com/igawa6/peanuts-native/blob/6eb10e52955e8094d7b47a8dd2baba91b656f46d/android/NOTICE.md); desativar LSFG não relicencia outros componentes. Antes de distribuir um binário, revise as licenças de todo o conteúdo efetivamente compilado, disponibilize o código correspondente e preserve avisos.

Uma edição pública instalável ainda requer o launcher genérico independente, build Android completo, revisão de conteúdo e testes em dispositivo. A edição privada 1.1.1 permanece intacta.
