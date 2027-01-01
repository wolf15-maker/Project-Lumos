#ifndef LUMOS_POLICY_H
#define LUMOS_POLICY_H
#include <stdint.h>
#ifdef __cplusplus
extern "C" {
#endif

/* Existing ABI, not a renderer. All times and memory are host observations. */
#define LUMOS006_ABI UINT32_C(0x00060001)
#define LUMOS007_ABI UINT32_C(0x00070001)
#define LUMOS007_FRESH UINT32_C(1)
#define LUMOS007_PAUSED UINT32_C(2)

typedef struct lumos007_input {
    uint32_t frame_us, target_us, mem_mib, flags;
} lumos007_input;

typedef struct lumos007_output {
    uint32_t prune_ms, prefetch, memory, late;
} lumos007_output;

uint32_t lumos006_abi(void);
void lumos006_frame(uint64_t now_ns, uint64_t target_ns);
uint32_t lumos006_delay_ms(uint64_t now_ns, uint64_t available_mib);
uint64_t lumos006_stat(uint32_t which);

/* On Android call once during single-threaded host startup, after importing
 * explicit settings and before starting rendering threads. This installs
 * default environment values. It is not safe to call concurrently with
 * unrelated environment mutations. */
uint32_t lumos007_abi(void);

/* Pass separate valid input and output structures. Returns 1 on a new
 * recommendation, 0 for invalid pointers or a busy policy. A 0 return must
 * not be treated as a new output. Host-owned settings override suggestions. */
int32_t lumos007_step(const lumos007_input *input, lumos007_output *output);
#ifdef __cplusplus
}
#endif
#endif
