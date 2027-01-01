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
