/* Original isolated Android JNI test. No game host or graphics work is loaded. */
#define _POSIX_C_SOURCE 200809L
#include <jni.h>
#include <stdint.h>
#include <stddef.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>

typedef struct { uint32_t frame_us, target_us, mem_mib, flags; } Input;
typedef struct { uint32_t prune_ms, prefetch, memory, late; } Output;
_Static_assert(sizeof(Input) == 16 && sizeof(Output) == 16, "Rust ABI");
_Static_assert(offsetof(Input, flags) == 12 && offsetof(Output, late) == 12, "Rust layout");
extern uint32_t lumos007_abi(void);
extern int32_t lumos007_step(const Input *, Output *);

static int equal_env(const char *key, const char *expected) {
    const char *value = getenv(key);
    return value && strcmp(value, expected) == 0;
}
static int sample(uint32_t frame, uint32_t mem, uint32_t flags, Output *out) {
    const Input i = {frame, 33333, mem, flags};
    return lumos007_step(&i, out) == 1;
}
static int healthy(Output *out) {
    for (int i = 0; i < 6; ++i)
        if (!sample(33333, 4096, 1, out)) return 0;
    return out->late == 0 && out->prune_ms == 4 && out->prefetch == 1 && out->memory == 0;
}
#define CHECK(cond, msg) do { if (!(cond)) return (*env)->NewStringUTF(env, "FAIL: " msg); } while (0)
JNIEXPORT jstring JNICALL Java_org_projectlumos_diagnostic_rust013_MainActivity_nativeRun(JNIEnv *env, jclass cls) {
    (void)cls;
    /* The affinity experiment is deliberately disabled only in this app process. */
    CHECK(setenv("LUMOS008", "0", 1) == 0, "disable CPU affinity trial");
    /* Preserve a deliberate per-process override through startup ABI handshake. */
    CHECK(setenv("DM_VK_ENC_SPIN", "175", 1) == 0, "set synthetic override");
    CHECK(lumos007_abi() == UINT32_C(0x00070001), "ABI mismatch");
    CHECK(equal_env("DM_VK_ENC_SPIN", "175"), "override was not preserved");
    CHECK(equal_env("DM_VK_ENC_BATCH", "4096") && equal_env("DM_VK_PUSH_DELTA", "1")
          && equal_env("DM_VK_PRUNE_MS", "4") && equal_env("DM_VK_IMG_RESERVE_MB", "1792")
          && equal_env("DM_VK_PCACHE_SAVE_S", "600") && equal_env("DM_VK_PCACHE_SAVE_SLOW_S", "600"),
          "startup defaults mismatch");
    CHECK(lumos007_step(NULL, NULL) == 0, "null ABI not rejected");
    Output o;
    CHECK(healthy(&o), "healthy baseline");
    for (int i=0; i < 2; ++i) CHECK(sample(45000, 4096, 1, &o) && o.late == 0, "late hysteresis");
    CHECK(sample(45000, 4096, 1, &o) && o.late == 1 && o.prune_ms == 2, "sustained late");
    CHECK(healthy(&o), "late recovery");
    for (int i=0; i<4; ++i) CHECK(sample(90000, 4096, 3, &o) && o.late == 0, "paused sample");
    for (int i=0; i<4; ++i) CHECK(sample(90000, 4096, 0, &o) && o.late == 0, "stale sample");
    CHECK(sample(33333, 500, 1, &o) && o.memory == 2 && o.prefetch == 0 && o.prune_ms == 0, "critical policy");
    CHECK(healthy(&o), "memory recovery");
    FILE *f = fopen("/proc/self/stat", "r");
    char line[1024];
    int available = f && fgets(line, sizeof line, f) != NULL;
    if (f) fclose(f);
    char report[900];
    snprintf(report, sizeof report,
        "LUMOS013_ANDROID_DIAG_PASS\n"
        "ABI=00070001\n"
        "PERFIL=7/7 (override preservado)\n"
        "QUADROS_SINTETICOS=PASS\n"
        "ATRASO_RECUPERACAO=PASS\n"
        "PAUSA_STALE=PASS\n"
        "MEMORIA_CRITICA_RECUPERACAO=PASS\n"
        "PROC_SELF_STAT=%s\n"
        "CPU_AFINIDADE=DESATIVADA_NO_TESTE\n"
        "MOTOR_JOGO=NAO_CARREGADO\n"
        "APK_LUMOS_ATUAL=INDEPENDENTE\n"
        "PERFORMANCE_EM_JOGO=NAO_MEDIDA", available ? "DISPONIVEL" : "INDISPONIVEL");
    return (*env)->NewStringUTF(env, report);
}
