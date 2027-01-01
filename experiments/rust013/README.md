# Rust013 — experimento de pressão de memória

Esta política é independente, experimental e **não está integrada na Beta preservada**. Não altera memória de GPU, resolução, afinidade, relógios, firmware, arquivos ou configurações. A recomendação afeta apenas novas tarefas especulativas em uma futura integração autorizada.

Motivação: no relatório anterior de desempenho Rust012-8, 35 de 36 registros internos de quadros de pelo menos 100 ms apresentaram major page faults; a duração mediana de GPU nestes registros foi 11,6 ms (dos 36, 30 tinham valor maior que zero). Isso é uma associação, não prova de causalidade. Os registros longframe não são um censo de todos os quadros apresentados.

Hipótese: reduzir novas tarefas especulativas por uma janela de pressão sustentada pode ajudar. Não sabemos se a redução de prefetch beneficiará o aplicativo; ela também pode aumentar trabalho obrigatório posterior. Os limiares de 64 faults/s e 1800 MiB, três amostras consecutivas, são valores de piloto, não foram validados em jogo. A retomada requer dez amostras tranquilas, com pelo menos 1200 MiB e no máximo 8 faults/s. Contadores inválidos, pausa e intervalos fora de 0,5–2,5 s limpam o estado e devolvem o controle à política existente. Não utilizar para interromper trabalho necessário.

Teste independente com Rust instalado:

```sh
rustc --edition=2021 --test pressure013.rs -o pressure013-tests
./pressure013-tests
```

O verificador de layout e a política da Beta não são alterados. Os testes Rust deste módulo devem ser compilados em ambiente com Rust; não foram executados no ambiente de edição. Nenhum APK novo foi criado.

Próxima validação: confirmar a recomendação primeiro em modo observação, depois comparar sessões equivalentes sem e com o guard, medindo quadros longos por tempo de sessão, faults, telemetria térmica e trabalho obrigatório. Descartar a mudança se a fluidez piorar. Não alterar o APK de referência.

## Resultado no aparelho

O usuário executou os sete testes unitários de `pressure013.rs` no Termux: **7 aprovados, 0 falhas**. Ainda não há teste de desempenho com a recomendação aplicada.

O [observador](observer013.rs) lê a contagem de faltas maiores do processo selecionado e a memória disponível pelo ADB, a aproximadamente 1 Hz. Não altera o aplicativo nem aplica recomendações. O Android pode negar a leitura de `/proc/<pid>/stat`; nesse caso deve parar, sem root ou tentativa de contornar controles. Não mede FPS nem detecta pausa automaticamente: a sessão deve manter o aplicativo sob teste em primeiro plano. O observador tem dois testes adicionais de parsing, ainda não executados no Android.

## Observação e variante limitada

O relatório recebido contém 151 amostras ao longo de 178,156 s, sem intervalos fora dos limites, mas falta o marcador de conclusão; portanto não é um PASS completo. A regra original recomendou adiar em 90 amostras (aproximadamente 109,5 s entre observações). Isso é demasiado prolongado para um primeiro teste. A partir dos mesmos estados de recomendação, uma simulação offline com janelas de até seis segundos e cooldown de 24 segundos gerou 21 amostras de adiamento (aproximadamente 26,1 s entre observações). A amostragem em torno de 1 Hz faz os intervalos observados ultrapassarem a janela nominal; a futura integração precisa verificar o prazo antes de admitir cada tarefa. Não representa ganho de FPS.

`bounded013.rs` mantém o detector original e limita seu efeito; `replay013.rs` permite reproduzir a comparação no relatório local. Os novos testes Rust ainda precisam ser compilados e executados. Nenhuma configuração foi aplicada e a Beta não foi alterada. Não publicar logs privados.

## Candidata experimental integrada no dispositivo

O gerador local foi compilado e passou em 29 testes unitários, validação ELF, teste Android da ABI e dos sete defaults, assinatura e comparação de payload (somente a biblioteca de política mudou). A instalação local foi bem-sucedida. A ponte de política existente é amostrada aproximadamente a cada segundo, portanto a janela nominal não é um prazo rígido de admissão dentro do host.

O registro de desempenho da candidata contém 28 janelas de pace (140,4 s, 29,78 FPS ponderados pela duração, mediana 30,0) e cinco intervenções confirmadas por `prefetch=0`, cada uma com cerca de 6,0 s, depois restauradas. Dos 14 registros internos de quadro acima de 100 ms, nenhum ocorreu dentro dessas cinco janelas (cerca de 30 s) e todos tiveram faltas maiores de página. A mediana dos registros acima de 100 ms foi 123,05 ms. A referência histórica Rust012-8 tem 60 janelas típicas (303,4 s, 28,79 FPS ponderados, mediana 30,0), excluída uma janela de 161,4 s com 0 FPS; 35 registros internos de quadro acima de 100 ms, excluído um intervalo excepcional próximo de 160 s, com mediana de 214,4 ms. Os trajetos e condições não foram controlados, e os logs não registram todos os quadros apresentados. A associação é promissora, mas não demonstra causalidade ou ganho universal. O APK original continua preservado; nenhum binário ou log privado foi publicado.

## Código integrado da candidata preferida

O usuário aprovou a fluidez da Rust013 Experimental no teste local em 31/12/2026. O [crate Rust integrado](integrated/) contém a implementação usada nessa candidata, com os módulos anteriores preservados, ABI existente, perfil de sete defaults e a política experimental limitada de pressão de memória. O crate pode ser testado independentemente com `cd experiments/rust013/integrated && cargo test`; a compilação `cargo build --release` gera somente a biblioteca de política para o alvo configurado, não um APK. Os 29 testes foram aprovados no aparelho; os resultados de desempenho acima são preliminares e não constituem garantia para outros dispositivos.

A Rust013 é a candidata preferida pelo usuário, não uma release estável. O código é público; **o APK completo não foi publicado**. A distribuição do instalador permanece pendente de confirmação dos direitos de redistribuição e das obrigações de licença dos demais componentes. A Beta local preservada e o APK instalado não foram alterados nesta publicação.
