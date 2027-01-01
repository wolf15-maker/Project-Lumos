/* Original Project Lumos lifecycle interface. Generic host only. */
#ifndef LUMOS013_LIFECYCLE_H
#define LUMOS013_LIFECYCLE_H
#include <stdint.h>
int lumos013_host_start(void);
void lumos013_host_stop(void);
void lumos013_frame_seen(void);
int lumos013_prune_budget(int configured);
void lumos013_spec_wait(void);
#endif
