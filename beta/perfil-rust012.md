# Project Lumos — perfil Rust012 Beta (candidato)

**Estado:** candidata compilada e assinada; inicialização do perfil interno confirmada em um aparelho Android ARM64 do desenvolvedor. APK ainda não publicado. Teste prolongado e verificação da distribuição pendentes.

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

## Validação inicial

O registro da inicialização confirmou os sete parâmetros com `default_instalado`, a ABI da política Rust007 e a inicialização do módulo Rust008. O motor reportou 30,0 FPS em uma amostra após a partida. Isso não comprova estabilidade prolongada nem ganhos de desempenho em outros dispositivos.

## Antes de abrir o teste

- [x] Compilar e verificar a assinatura do candidato (relatório local de geração aprovado).
- [x] Confirmar a aplicação automática dos sete valores sem configuração manual e a inicialização das políticas Rust007/008 no motor.
- [ ] Confirmar a preservação dos dados, driver e estabilidade em uma sessão prolongada de jogo.
- [ ] Testar desempenho e estabilidade em outros aparelhos Android ARM64.
- [ ] Confirmar os direitos de redistribuição de todos os componentes e fornecer os avisos e código-fonte correspondente exigidos pelas licenças.
- [ ] Excluir dados pessoais, chaves privadas e conteúdo proprietário sem autorização da distribuição.

Nenhum APK, jogo, firmware, save, cache ou chave privada acompanha esta página. A disponibilização de um APK completo depende da validação técnica e de distribuição. Não há download público nesta etapa.

## Código publicado

- [Módulo Rust de configuração de inicialização](profile012.rs), com testes unitários de valores padrão e precedência das configurações explícitas.
- [Valores padrão em formato de arquivo de ambiente](perfil-padrao.env).

O módulo é uma parte isolada da configuração, não um motor, instalador ou APK autônomo. A integração completa requer uma base autorizada e compatível.

## Auditoria da candidata

O inventário local corresponde ao hash da candidata compilada indicada no relatório de geração. A conferência de nomes dos arquivos não localizou extensões típicas de imagens de jogo ou chaves de assinatura, mas identificou 228 arquivos de perfis gráficos e pacotes ZIP internos cuja composição e origem ainda precisam ser verificadas. A correspondência completa entre o código-fonte disponível e todos os componentes binários não foi demonstrada. Por isso a distribuição do APK continua pendente; estes arquivos não foram publicados.

## Inventário recursivo (somente leitura)

O [auditor de APK](audit_apk.py) e os [testes sintéticos](test_audit_apk.py) estão disponíveis. O auditor calcula SHA-256 do APK e das entradas, inspeciona ZIPs internos dentro dos limites estabelecidos, classifica formatos opacos e sinaliza nomes potencialmente sensíveis. Não extrai arquivos nem executa componentes. O inventário não demonstra autorização de redistribuição, ausência de material privado ou correspondência entre fonte e binário. A distribuição continua pendente. Relatórios reais não devem ser publicados sem revisão de privacidade.

### Resultado do inventário recursivo

- 465 entradas no APK e 1.904 entradas dentro dos três ZIPs (2.369 no total); nenhuma falha ou limite de leitura reportado.
- 29 avisos de licença identificados pela ferramenta. Dos 23 avisos sob a pasta de avisos upstream, todos correspondem por SHA-256 aos arquivos da cópia de fonte de referência disponível.
- 228 perfis gráficos e 655 arquivos em diretórios específicos de jogos dentro do pacote de ferramentas. As categorias não se sobrepõem; incluem 146 arquivos chamados `shader_map.tsv`. A origem e as permissões de distribuição desses dados ainda não foram demonstradas.
- A referência de fontes disponível possui 44 correspondências exatas dos 655 arquivos específicos de jogos e 530 dos outros 561 arquivos do pacote de ferramentas, considerando o mesmo caminho relativo. Ausência de correspondência nessa referência isolada não prova que um arquivo seja proprietário. A correspondência de todos os componentes nativos continua não demonstrada.

O inventário estrutural está concluído. Não é necessário repetir a mesma varredura. O próximo requisito é uma base de compilação autorizada com fontes correspondentes, dependências identificadas e exclusão de conteúdo de terceiros sem permissão. A reconstrução e os testes de uma distribuição limpa ainda não foram executados. Nenhum relatório privado ou binário foi publicado nesta atualização.
