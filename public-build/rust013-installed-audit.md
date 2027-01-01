# Rust013 — auditoria da candidata instalada

**Estado:** candidata local aprovada em teste informal pelo desenvolvedor; APK integral ainda não publicado.

## Identidade verificada no dispositivo

- Nome pretendido da distribuição: `Project-Lumos-Rust013.apk`
- SHA-256: `9318df87b646000e4370cad59af1af25635023823352aa1096d0f32464bc1494`
- O APK extraído pelo ADB é idêntico em SHA-256 ao Rust013 Experimental instalado.
- Comparação com a Beta Rust012: somente `lib/arm64-v8a/liblumos007_policy.so` apresentou diferença de CRC. O gerador Rust013 também validou que somente essa biblioteca de payload foi modificada.

## Inventário anterior e análise do código disponível

O inventário da Beta (SHA-256 `6064c727bd3ded748c2483b7b7df36e1c6421df714e67e0763df467f7a76ac6f`) leu 465 entradas do APK e 1904 entradas internas, sem erro ou limite de leitura. Não foram encontrados arquivos com extensão NSP, XCI, NCA, RomFS, NRO, NSO, PAK, UCAS ou UTOC. Isso não constitui garantia de inexistência de material protegido: extensões e hashes não provam a origem de conteúdo.

| Tipo de perfil | Arquivos | Bytes | Vazios |
|---|---:|---:|---:|
| profile.bin | 76 | 927200 | 0 |
| pairs | 76 | 11094608 | 7 |
| seed | 76 | 7691008 | 27 |
| Total | 228 | 19712816 | 34 |

No checkpoint de fontes recuperado, `dm/peanuts/profile/gen_runtime_profile.py` e `android/app/build.gradle` descrevem, respectivamente, as configurações serializadas do host, pares de identificadores de shaders para preparação de pipelines e sementes de pré-aquecimento. Não são, por essa classificação, 228 jogos. A correspondência individual dos perfis com as entradas originais e os direitos de redistribuição não foram verificados. Nenhuma das 49 sementes não vazias teve o arquivo `vk_prewarm.bin` correspondente disponível no checkpoint analisado. O mecanismo de build também permite sementes de release externas.

## Pendências para a versão integral

- Identificar a origem e as condições de redistribuição dos dados embutidos, inclusive sementes e imagens de interface.
- Disponibilizar o código-fonte correspondente aos binários efetivamente distribuídos, incluindo modificações, receitas de build e avisos aplicáveis. O aviso de licença da origem identifica o tradutor de shaders e o host como componentes sujeitos a GPL-3.0-or-later; o inventário confirma a presença de `libdmsh_xlate.so` e `libnxhost.so`. A recuperação anterior não reproduziu o host instalado integralmente.
- O APK de diagnóstico/Host Preview compilado separadamente não é a candidata instalada e não pode ser anunciado como seu equivalente funcional.

Este registro publica apenas metadados de auditoria e não contém o APK, código ou recursos de jogos, chaves, saves, caches ou credenciais. Nenhuma mudança foi aplicada ao dispositivo.
