# Project Lumos — perfil Rust012 Beta (candidato)

**Estado:** preparação de uma versão candidata; APK ainda não publicado. A integração será validada em Android ARM64 antes da abertura do teste público.

## Perfil proposto

Os valores abaixo correspondem ao perfil de configuração selecionado para testes no desenvolvedor. Não representam garantia de desempenho em outros aparelhos.

| Parâmetro | Valor |
|---|---:|
| DM_VK_ENC_SPIN | 100 |
| DM_VK_ENC_BATCH | 4096 |
| DM_VK_PUSH_DELTA | 1 |
| DM_VK_PRUNE_MS | 4 |
| DM_VK_IMG_RESERVE_MB | 1792 |
| DM_VK_PCACHE_SAVE_S | 600 |
| DM_VK_PCACHE_SAVE_SLOW_S | 600 |

A candidata mantém a política Rust007/008, respeita configurações explícitas do usuário, não integra as alterações experimentais Rust009/010 e pretende conservar o motor, o driver e os recursos do APK de referência. O orçamento de limpeza de texturas fica fixo em 4 ms neste perfil; esse parâmetro não é adaptado pela política Rust007 enquanto estiver definido. A reserva de 2048 MiB não foi selecionada.

## Antes de abrir o teste

- [ ] Compilar e verificar a assinatura do candidato.
- [ ] Confirmar a aplicação dos valores sem configuração manual, a inicialização e a preservação dos dados.
- [ ] Testar desempenho e estabilidade em Android ARM64.
- [ ] Confirmar os direitos de redistribuição de todos os componentes e fornecer os avisos e código-fonte correspondente exigidos pelas licenças.
- [ ] Excluir dados pessoais, chaves privadas e conteúdo proprietário sem autorização da distribuição.

Nenhum APK, jogo, firmware, save, cache ou chave privada acompanha esta página. A disponibilização de um APK completo depende da validação técnica e de distribuição. Não há download público nesta etapa.
