#define _POSIX_C_SOURCE 200809L
#include "lumos013_lifecycle.h"
#include <pthread.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <errno.h>
#include <limits.h>
#ifdef __ANDROID__
#include <android/log.h>
#define LOG(...) __android_log_print(ANDROID_LOG_INFO, "nxnative", __VA_ARGS__)
#else
#define LOG(...) fprintf(stderr, __VA_ARGS__)
#endif

extern int nxhost_fps(float *, int);
extern int nxhost_paused(void);
typedef struct { uint32_t frame_us, target_us, mem_mib, flags; } policy_in;
typedef struct { uint32_t prune_ms, prefetch, memory, late; } policy_out;
_Static_assert(sizeof(policy_in)==16 && sizeof(policy_out)==16, "Rust ABI");
extern uint32_t lumos013_decision_abi(void);
extern int32_t lumos013_decision_step(const policy_in *, policy_out *);

static _Atomic uint64_t frames, advice;
static atomic_int running;
static pthread_t worker;
static int created; // called only by the launcher's start/stop lifecycle
static uint32_t target_us;

/* One atomic message prevents mismatched expiry and value. 0 means no advice.
 * A stalled worker can't leave a restriction set indefinitely. */
static uint64_t now_ms(void) {
    struct timespec t;
    if (clock_gettime(CLOCK_MONOTONIC, &t)) return 0;
    return (uint64_t)t.tv_sec * 1000u + (uint64_t)t.tv_nsec / 1000000u;
}
static uint64_t pack(uint64_t now, unsigned prune, unsigned prefetch) {
    if (!now || now > (UINT64_MAX >> 4) - 1500 ||
        (prune != 0 && prune != 2 && prune != 4) || prefetch > 1) return 0;
    return ((now + 1500) << 4) | (prune + 1u) | (prefetch ? 0u : 8u);
}
static int budget_at(int configured, uint64_t now, uint64_t word, int paused) {
    if (configured >= 0) return configured; // explicit override always wins
    if (!word || !now || paused || now >= (word >> 4)) return 0;
    unsigned b = (unsigned)(word & 7u);
    return b == 1 || b == 3 || b == 5 ? (int)b - 1 : 0;
}
void lumos013_frame_seen(void) {
    atomic_fetch_add_explicit(&frames, 1, memory_order_relaxed);
}
int lumos013_prune_budget(int configured) {
    if (configured >= 0) return configured;
    uint64_t word = atomic_load_explicit(&advice, memory_order_acquire);
    if (!word) return 0;
    return budget_at(configured, now_ms(), word, nxhost_paused());
}

static uint64_t clamp_defer(uint64_t word, uint64_t now, uint64_t *start) {
    if (!(word & 8u) || !now) { *start = 0; return word; }
    if (!*start) *start = now;
    if (now < *start || now - *start >= 6000) return word & ~UINT64_C(8);
    uint64_t limit = *start + 6000;
    if ((word >> 4) > limit) return (limit << 4) | (word & 15u);
    return word;
}
static int defer_at(uint64_t word, uint64_t now, int paused) {
    return now && !paused && (word & 8u) && now < (word >> 4);
}
/* Called before the existing speculative gate acquires its lock. This never
 * admits a job, cancels a job or holds the frame path. The existing gate runs
 * unchanged afterwards. A single wait is bounded even if telemetry is stalled. */
void lumos013_spec_wait(void) {
    uint64_t word = atomic_load_explicit(&advice, memory_order_acquire);
    if (!(word & 8u)) return;
    uint64_t start = now_ms(), now = start;
    while (start && now >= start && now - start < 6000 &&
           defer_at(word, now, nxhost_paused())) {
        struct timespec delay = {0, 50000000};
        nanosleep(&delay, NULL);
        now = now_ms();
        word = atomic_load_explicit(&advice, memory_order_acquire);
    }
}

static uint32_t available_mib(void) {
    FILE *f = fopen("/proc/meminfo", "r");
    if (!f) return 0;
    char line[160];
    unsigned long long kb;
    uint32_t result = 0;
    while (fgets(line, sizeof line, f)) {
        if (sscanf(line, "MemAvailable: %llu kB", &kb) == 1) {
            result = kb / 1024u <= UINT32_MAX ? (uint32_t)(kb / 1024u) : 0;
            break;
        }
    }
    fclose(f);
    return result;
}
static uint64_t sample(uint64_t previous, uint64_t current, int paused,
                       float ms, uint32_t memory, uint64_t now) {
    int valid = !paused && current > previous && memory != 0 &&
                ms >= 1.0f && ms < 10000.0f;
    policy_in in = {valid ? (uint32_t)(ms * 1000.0f) : 0,
                    target_us, memory, (valid ? 1u : 0u) | (paused ? 2u : 0u)};
    policy_out out = {0};
    if (!lumos013_decision_step(&in, &out) || !valid ||
        out.prefetch > 1 || out.memory > 2 || out.late > 1) return 0;
    return pack(now, out.prune_ms, out.prefetch);
}
static void *loop(void *unused) {
    (void)unused;
    uint64_t previous = atomic_load_explicit(&frames, memory_order_relaxed);
    uint64_t defer_start = 0;
    int last = -1, last_defer = -1;
    while (atomic_load_explicit(&running, memory_order_acquire)) {
        struct timespec delay = {1, 0};
        while (nanosleep(&delay, &delay) && errno == EINTR) {}
        if (!atomic_load_explicit(&running, memory_order_acquire)) break;
        uint64_t current = atomic_load_explicit(&frames, memory_order_relaxed);
        int paused = nxhost_paused();
        float fps[3] = {0};
        float ms = !paused && current > previous && nxhost_fps(fps, 3) ? fps[2] : 0;
        uint32_t memory = available_mib();
        uint64_t now = now_ms();
        uint64_t word = clamp_defer(sample(previous, current, paused, ms, memory, now), now, &defer_start);
        previous = current;
        atomic_store_explicit(&advice, word, memory_order_release);
        int state = word ? (int)(word & 7u)-1 : -1;
        int defer = (word & 8u) != 0;
        if (state != last || defer != last_defer) {
            LOG("[lumos013-host] prune_ms=%d defer_speculative=%d (negative = host default; override wins)\n", state, defer);
            last = state; last_defer = defer;
        }
    }
    atomic_store_explicit(&advice, 0, memory_order_release);
    return NULL;
}
__attribute__((visibility("default")))
int lumos013_host_start(void) {
    if (created) return 1;
    const char *enabled = getenv("LUMOS013_GENERIC");
    const char *target = getenv("LUMOS013_TARGET_US");
    if (!enabled || strcmp(enabled, "1") || !target || !*target ||
        lumos013_decision_abi() != 0x000d0001u) return 0;
    char *end;
    errno = 0;
    unsigned long us = strtoul(target, &end, 10);
    if (errno || *end || us < 4000 || us > 200000) return 0;
    target_us = (uint32_t)us;
    atomic_store_explicit(&advice, 0, memory_order_release);
    atomic_store_explicit(&running, 1, memory_order_release);
    if (pthread_create(&worker, NULL, loop, NULL)) {
        atomic_store_explicit(&running, 0, memory_order_release);
        return 0;
    }
    created = 1;
    LOG("[lumos013-host] enabled, target_us=%u; no affinity or environment mutation\n", target_us);
    return 1;
}
__attribute__((visibility("default")))
void lumos013_host_stop(void) {
    atomic_store_explicit(&running, 0, memory_order_release);
    atomic_store_explicit(&advice, 0, memory_order_release);
    if (created) { pthread_join(worker, NULL); created = 0; }
}

#ifdef LUMOS013_TEST
#include <assert.h>
static int mock_pause, mock_bad, mock_called;
static uint32_t mock_prune = 2;
int nxhost_fps(float *v, int n) { (void)v; (void)n; return 0; }
int nxhost_paused(void) { return mock_pause; }
uint32_t lumos013_decision_abi(void) { return 0x000d0001u; }
int32_t lumos013_decision_step(const policy_in *in, policy_out *out) {
    ++mock_called;
    assert(in->target_us == 33333);
    *out = (policy_out){mock_prune, 1, 0, 0};
    return !mock_bad;
}
int main(void) {
    target_us = 33333;
    uint64_t a = sample(10, 40, 0, 33.33f, 1900, 1000);
    assert(a && budget_at(-1, 1001, a, 0) == 2);
    assert(budget_at(0, 1001, a, 0) == 0);
    assert(budget_at(17, 1001, a, 0) == 17);
    assert(budget_at(-1, 2500, a, 0) == 0);
    assert(budget_at(-1, 1001, a, 1) == 0);
    assert(!sample(10, 10, 0, 33.33f, 1900, 1000));
    assert(!sample(10, 40, 1, 33.33f, 1900, 1000));
    assert(!sample(10, 40, 0, 33.33f, 0, 1000));
    assert(!sample(10, 40, 0, 0, 1900, 1000));
    mock_prune = 7;
    assert(!sample(10, 40, 0, 33.33f, 1900, 1000));
    mock_bad = 1;
    assert(!sample(10, 40, 0, 33.33f, 1900, 1000));
    assert(mock_called == 7);
    uint64_t d = pack(1000, 4, 0);
    assert(defer_at(d, 1001, 0));
    assert(!defer_at(d, 2500, 0));
    assert(!defer_at(d, 1001, 1));
    assert(!defer_at(pack(1000, 4, 1), 1001, 0));
    assert(budget_at(-1, 1001, d, 0) == 4);
    uint64_t start = 0;
    assert(clamp_defer(d, 1000, &start) == d && start == 1000);
    uint64_t late = clamp_defer(pack(6500, 4, 0), 6500, &start);
    assert((late >> 4) == 7000 && !defer_at(late, 7000, 0));
    assert(!(clamp_defer(pack(7000, 4, 0), 7000, &start) & 8u));
    assert(!clamp_defer(0, 7500, &start) && !start);
    unsetenv("LUMOS013_GENERIC");
    assert(!lumos013_host_start());
    lumos013_host_stop();
    puts("LUMOS013_LIFECYCLE_TEST_PASS");
    return 0;
}
#endif
