# Android diagnostic validation

2027-01-01 — user-reported POCO F6 result (not independently instrumented).

Build: https://github.com/wolf15-maker/Project-Lumos/actions/runs/53084573022

```text
LUMOS013_ANDROID_DIAG_PASS
ABI=00070001
PERFIL=7/7 (override preservado)
QUADROS_SINTETICOS=PASS
ATRASO_RECUPERACAO=PASS
PAUSA_STALE=PASS
MEMORIA_CRITICA_RECUPERACAO=PASS
PROC_SELF_STAT=DISPONIVEL
CPU_AFINIDADE=DESATIVADA_NO_TESTE
MOTOR_JOGO=NAO_CARREGADO
APK_LUMOS_ATUAL=INDEPENDENTE
PERFORMANCE_EM_JOGO=NAO_MEDIDA
```

Scope: isolated policy JNI runtime only. Host execution, launcher integration, game performance and production distribution remain unverified.
