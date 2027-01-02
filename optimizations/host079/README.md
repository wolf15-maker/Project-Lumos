# Host079 — GPU virtual adaptativa

Contribuição experimental do Project Lumos para um host Vulkan ARM64 genérico. Este diretório preserva o código original da arena adaptativa de snapshots de texel buffers e o seu teste sintético. Não é um APK completo e não inclui o motor base, dados de jogos, firmware, chaves, driver ou saves.

## Implementação

- 384 views por slot de submissão, 8 slots no ambiente de referência.
- Buffer de 2 MiB por slot; limite de até 3 MiB por alocação real, incluindo requisitos do driver.
- Reutilização por tamanho e formato; o conteúdo é copiado novamente para cada snapshot.
- Reciclagem de views frias sob pressão, somente após confirmação do progresso tanto pelo host quanto pela timeline Vulkan.
- Fallback original quando o slot não está disponível ou a alocação falha. Sem espera adicional na arena.

O arquivo `pool.inc` depende dos tipos Vulkan e callbacks do host. Não é uma biblioteca autônoma. O arquivo `test_pool.c` fornece um modelo independente de teste, com Vulkan simulado.

## Teste local

```sh
cc -std=gnu11 -O2 -fsanitize=undefined test_pool.c -o test_pool
./test_pool
```

Resultado verificado: recuperação de 384 views frias, bloqueio de reciclagem enquanto a timeline não terminou, limpeza em falha de alocação e 448.000 bindings aleatórios aprovados. O teste não substitui a validação em uma GPU física.

## Medição no dispositivo de referência

POCO F6, Adreno 735, Turnip R2. Amostras de execução em cenas com pelo menos 1000 draws por quadro; janelas de aproximadamente 5 s.

| Versão | Duração | FPS médio | CPU de gravação mediana | Preparação mediana |
| --- | ---: | ---: | ---: | ---: |
| Host078 | 45 s | 27,17 | 24,7 ms | 29,2 ms |
| Host079 | 115 s | 29,75 | 18,3 ms | 20,6 ms |

As medições não são uma repetição controlada do mesmo percurso. O Host079 foi retomado como candidato de referência após o usuário perceber pior desempenho com a variante Host080. Não há garantia de 30 FPS em todas as áreas.

## Estado da distribuição

Publicado: módulo original e teste sintético. O APK local Host079 não foi publicado neste repositório; a distribuição de um binário completo depende da disponibilidade do artefato e da verificação de suas licenças e de seu código-fonte correspondente. A edição Community tem um processo de build separado. Consulte [as licenças e os créditos da edição Community](../../public-build/community/README.md).
