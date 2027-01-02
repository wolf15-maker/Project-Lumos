
#define _GNU_SOURCE
#include <stdio.h>
#include <string.h>
#include <stddef.h>
#include <assert.h>
typedef struct {const char*name;char*base;size_t ro_off,key_page_off;} Mod;
static Mod *g_mod;
static int g_nmod;
/* Lumos Host078: do not launch an SDK explicitly built for Ounce.
 * Check freshly mapped modules before relocation or user execution, rather
 * than trusting the cached SDK identity or pretending Ounce is NX. */
static int lumos_sdk_is_switch2(void) {
    for (int i = 0; i < g_nmod; ++i) {
        if (strcmp(g_mod[i].name, "sdk")) continue;
        const char *b = (const char *)g_mod[i].base + g_mod[i].ro_off;
        const char *e = (const char *)g_mod[i].base + g_mod[i].key_page_off;
        if (e >= b && memmem(b, (size_t)(e - b), "spec: Ounce", 11)) return 1;
    }
    return 0;
}
/* Old compatibility symbols remain for other host modules. */
int dm_sdk_ounce(void) { return 0; }
int dm_sdk_nvn2_item(unsigned item, int *out) { (void)item; (void)out; return 0; }


int main(void){
  char nx[]="xxxx spec: NX foo";
  char n2[]="xxxx spec: Ounce foo";
  Mod mods[2]={{"main",n2,0,sizeof n2},{"sdk",nx,0,sizeof nx}};
  g_mod=mods;g_nmod=2;
  assert(!lumos_sdk_is_switch2());
  mods[1].base=n2;mods[1].key_page_off=sizeof n2;
  assert(lumos_sdk_is_switch2());
  mods[1].ro_off=sizeof n2;assert(!lumos_sdk_is_switch2());
  mods[1].ro_off=0;g_nmod=0;assert(!lumos_sdk_is_switch2());
  g_nmod=2;mods[1].name="other";assert(!lumos_sdk_is_switch2());
  assert(dm_sdk_ounce()==0&&dm_sdk_nvn2_item(0,0)==0);
  puts("NX_ACCEPT_OUNCE_REJECT_MARKER_PASS");
}
