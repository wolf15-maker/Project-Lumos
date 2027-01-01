/* Project Lumos: diagnostic ABI bridge, not a production launcher.
 * Test samples only; never changes renderer settings or calls game code.
 * Init is designed for the single-threaded startup phase. */
#include <stddef.h>
#include <stdint.h>
#include <stdatomic.h>

#ifndef LUMOS013_MOCK_TEST
#include "input_android.h"
#include "vk_android.h"
#else
int nxhost_fps(float *, int);
int nxhost_paused(void);
#endif
extern void nxhost_env_changed(void);

typedef struct { uint32_t frame_us, target_us, mem_mib, flags; } lumos013_input;
typedef struct { uint32_t prune_ms, prefetch, memory, late; } lumos013_output;
_Static_assert(sizeof(lumos013_input) == 16 && sizeof(lumos013_output) == 16, "Rust ABI size");
_Static_assert(offsetof(lumos013_input, flags) == 12 && offsetof(lumos013_output, late) == 12, "Rust ABI layout");
extern uint32_t lumos007_abi(void);
extern int32_t lumos007_step(const lumos013_input *, lumos013_output *);

static atomic_bool ready;

__attribute__((visibility("default"))) int lumos013_probe_init(void) {
    int ok = lumos007_abi() == UINT32_C(0x00070001);
    atomic_store_explicit(&ready, ok, memory_order_release);
    return ok;
}

/* Resolve the hook at link time; don't invoke it in this diagnostic. */
__attribute__((visibility("default"))) void (*lumos013_probe_env_hook(void))(void) {
    return nxhost_env_changed;
}

/* The caller supplies target period and memory; no fixed device/frame limit.
 * Paused/stale inputs still reset Rust's counters, but their output is discarded. */
__attribute__((visibility("default")))
int lumos013_probe_sample(uint32_t target_us, uint32_t mem_mib, lumos013_output *out) {
    if (!out || target_us < 4000 || target_us > 200000 ||
        !atomic_load_explicit(&ready, memory_order_acquire)) return 0;
    float fps[3] = {0};
    int paused = nxhost_paused();
    /* Both comparisons reject NaNs; upper bound also excludes overflow. */
    int fresh = !paused && nxhost_fps(fps, 3) && fps[2] > 0.0f && fps[2] < 10000.0f;
    lumos013_input in = {fresh ? (uint32_t)(fps[2] * 1000.0f) : 0,
                         target_us, mem_mib, (fresh ? 1u : 0u) | (paused ? 2u : 0u)};
    lumos013_output v;
    if (!lumos007_step(&in, &v) || !fresh || paused) return 0;
    if ((v.prune_ms != 0 && v.prune_ms != 2 && v.prune_ms != 4) ||
        v.prefetch > 1 || v.memory > 2 || v.late > 1) return 0;
    *out = v;
    return 1;
}

#ifdef LUMOS013_MOCK_TEST
#include <assert.h>
#include <stdio.h>
static int mock_paused, mock_valid = 1, mock_env_changes;
static float mock_ms = 33.333f;
int nxhost_fps(float *out, int n) {
    assert(n == 3);
    if (!mock_valid) return 0;
    out[0] = 30; out[1] = 30; out[2] = mock_ms;
    return 1;
}
int nxhost_paused(void) { return mock_paused; }
void nxhost_env_changed(void) { ++mock_env_changes; }

int main(void) {
    lumos013_output v = {99, 99, 99, 99};
    assert(!lumos013_probe_sample(33333, 4000, &v));
    assert(lumos013_probe_init());
    assert(lumos013_probe_env_hook() == nxhost_env_changed);
    assert(!lumos013_probe_sample(33333, 4000, NULL));
    assert(!lumos013_probe_sample(0, 4000, &v));
    assert(lumos013_probe_sample(33333, 4000, &v));
    assert(v.prune_ms == 4 && v.prefetch == 1 && v.memory == 0 && v.late == 0);
    mock_ms = 50;
    for (int i = 0; i < 2; ++i) {
        assert(lumos013_probe_sample(33333, 4000, &v));
        assert(v.late == 0);
    }
    assert(lumos013_probe_sample(33333, 4000, &v));
    assert(v.late == 1 && v.prune_ms == 2);
    mock_paused = 1;
    v = (lumos013_output){99, 99, 99, 99};
    assert(!lumos013_probe_sample(33333, 4000, &v) && v.prune_ms == 99);
    mock_paused = 0; mock_valid = 0;
    assert(!lumos013_probe_sample(33333, 4000, &v) && v.prune_ms == 99);
    mock_valid = 1; mock_ms = 33.333f;
    for (int i = 0; i < 6; ++i) assert(lumos013_probe_sample(33333, 4000, &v));
    assert(v.late == 0 && v.prune_ms == 4);
    assert(lumos013_probe_sample(33333, 500, &v));
    assert(v.memory == 2 && v.prefetch == 0 && v.prune_ms == 0);
    assert(mock_env_changes == 0);
    puts("LUMOS013_MOCK_BRIDGE_PASS (Rust decisions only; no host settings changed)");
    return 0;
}
#endif
