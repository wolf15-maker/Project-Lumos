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

## Inspeção direta do APK fornecido — 2027-01-01

A cópia entregue pelo desenvolvedor foi lida diretamente. SHA-256 integral: igual ao APK instalado registrado acima. ZIP válido, sem entradas duplicadas, 465 arquivos de primeiro nível e três arquivos ZIP internos. Comparação de SHA-256 por entrada com a auditoria Beta confirmou exatamente uma diferença, `lib/arm64-v8a/liblumos007_policy.so`. A biblioteca do motor permanece idêntica. Não foram encontradas extensões de ROM ou de áudio de jogo nos arquivos inspecionados. As imagens de interface examinadas são ilustrações com a marca do projeto; não foi identificada uma captura de tela de jogo nelas, mas a autoria não foi certificada.

O `assets/pack/tools.zip` contém tabelas e scripts específicos de títulos: mapas e identificadores de shaders, fatos de tradução, manifestos e patches. Os cabeçalhos das próprias tabelas atribuem parte dos dados a extrações de material dos jogos. Há também um patch com aviso CC BY-NC 4.0 e dados de alteração de arquivos de jogo. Isso é diferente de incluir ROMs completas, mas requer atenção às condições de distribuição. O aviso de licença GPL-3.0-or-later do host e tradutor está efetivamente dentro do APK. O código-fonte correspondente ao binário modificado ainda não está identificado integralmente. O APK recebido não foi publicado, alterado, reempacotado ou enviado a terceiros.
