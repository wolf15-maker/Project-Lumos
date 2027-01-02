#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <stdio.h>
#include <assert.h>
#include <limits.h>
typedef uint64_t VkDeviceSize,VkBuffer,VkDeviceMemory,VkBufferView,VkSemaphore;
typedef uint32_t VkFormat,VkMemoryPropertyFlags;
typedef struct {int sType;VkDeviceSize size;unsigned usage,sharingMode;} VkBufferCreateInfo;
typedef struct {VkDeviceSize size;uint32_t memoryTypeBits;} VkMemoryRequirements;
typedef struct {int sType;VkDeviceSize allocationSize;uint32_t memoryTypeIndex;} VkMemoryAllocateInfo;
typedef struct {int sType;VkBuffer buffer;VkFormat format;VkDeviceSize offset,range;} VkBufferViewCreateInfo;
#define VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO 1
#define VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO 2
#define VK_STRUCTURE_TYPE_BUFFER_VIEW_CREATE_INFO 3
#define VK_BUFFER_USAGE_UNIFORM_TEXEL_BUFFER_BIT 4
#define VK_SHARING_MODE_EXCLUSIVE 0
#define VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT 1
#define VK_MEMORY_PROPERTY_HOST_COHERENT_BIT 2
#define VK_MEMORY_PROPERTY_HOST_CACHED_BIT 4
#define VK_NULL_HANDLE 0
#define VK_WHOLE_SIZE UINT64_MAX
enum {NSLOT=8};
static uint64_t g_tbc_sub=1;
static unsigned g_slot;
static uint64_t g_vs_reuse,g_vs_create,g_vs_fallback,g_vs_blocked;
static uint64_t g_vs_reclaimed,g_vs_noentry,g_vs_nospace,g_vs_viewfail;
static struct {uint64_t dev,tl;} V={1,2};
static uint64_t done,real,expected,reqsize=2u<<20;
static int failing,hang,readfail,queryfail;
static unsigned buffers,mems,views,destroyed,freed;
static uint8_t *mem[32];
static struct {uint64_t mem,size;} bufs[32];
static struct {VkBuffer b;VkDeviceSize n,off;VkFormat fmt;uint64_t used;int live;} vi[1000000];
static uint64_t vka_done(void){return done;}
static int vka_hung(void){return hang;}
static uint32_t vka_mem_type(uint32_t p,VkMemoryPropertyFlags f,VkMemoryPropertyFlags a){return failing==2?UINT32_MAX:0;}
static void vka_mem_grew(uint64_t n){assert(n<=3u<<20);}
static int createbuf(uint64_t d,const VkBufferCreateInfo *bi,void *x,VkBuffer *b){if(failing==1)return 1;assert(bi->usage==VK_BUFFER_USAGE_UNIFORM_TEXEL_BUFFER_BIT);*b=++buffers;bufs[*b].size=bi->size;return 0;}
static void req(uint64_t d,VkBuffer b,VkMemoryRequirements *r){r->size=reqsize;r->memoryTypeBits=1;}
static int alloc(uint64_t d,const VkMemoryAllocateInfo *a,void*x,VkDeviceMemory *m){if(failing==3)return 1;*m=++mems;mem[*m]=calloc(1,a->allocationSize);assert(mem[*m]);return 0;}
static int bind(uint64_t d,VkBuffer b,VkDeviceMemory m,uint64_t o){if(failing==4)return 1;bufs[b].mem=m;return 0;}
static int map(uint64_t d,VkDeviceMemory m,uint64_t o,uint64_t n,int f,void **p){if(failing==5)return 1;*p=mem[m];return 0;}
static void unmap(uint64_t d,VkDeviceMemory m){}
static void destroy(uint64_t d,VkBuffer b,void*x){destroyed++;}
static void free_mem(uint64_t d,VkDeviceMemory m,void*x){freed++;free(mem[m]);mem[m]=NULL;}
static int createview(uint64_t d,const VkBufferViewCreateInfo *c,void*x,VkBufferView *v){if(failing==6)return 1;assert(c->offset%64==0 && c->offset+c->range<=bufs[c->buffer].size);*v=++views;assert(*v<1000000);vi[*v]=(typeof(vi[0])){c->buffer,c->range,c->offset,c->format,0,1};return 0;}
static void destroyview(uint64_t d,VkBufferView v,void*x) {
    assert(vi[v].live && vi[v].used!=g_tbc_sub);
    vi[v].live=0;
}
static int counter(uint64_t d,VkSemaphore s,uint64_t*out){if(queryfail)return 1;*out=real;return 0;}
static struct {
    int(*vkCreateBuffer)(uint64_t,const VkBufferCreateInfo*,void*,VkBuffer*);
    void(*vkGetBufferMemoryRequirements)(uint64_t,VkBuffer,VkMemoryRequirements*);
    int(*vkAllocateMemory)(uint64_t,const VkMemoryAllocateInfo*,void*,VkDeviceMemory*);
    int(*vkBindBufferMemory)(uint64_t,VkBuffer,VkDeviceMemory,uint64_t);
    int(*vkMapMemory)(uint64_t,VkDeviceMemory,uint64_t,uint64_t,int,void**);
    void(*vkUnmapMemory)(uint64_t,VkDeviceMemory);
    void(*vkDestroyBuffer)(uint64_t,VkBuffer,void*);
    void(*vkFreeMemory)(uint64_t,VkDeviceMemory,void*);
    int(*vkCreateBufferView)(uint64_t,const VkBufferViewCreateInfo*,void*,VkBufferView*);
    void(*vkDestroyBufferView)(uint64_t,VkBufferView,void*);
    int(*vkGetSemaphoreCounterValue)(uint64_t,VkSemaphore,uint64_t*);
} vk={createbuf,req,alloc,bind,map,unmap,destroy,free_mem,createview,destroyview,counter};
static int vka_tex_gw_read(uint64_t addr,uint64_t n,void *p){if((addr&1) || readfail)return 0;memset(p,(int)addr,n);return 1;}
static int cpu_read(uint64_t addr,void*p,size_t n){if(readfail)return 0;memset(p,(int)addr,n);return 1;}
#include "pool.inc"
static VkBufferView take(uint64_t a,uint64_t n,VkFormat f,uint64_t fence){
    VkBufferView v=vs_take(a,n,f,64,fence);if(!v)return 0;
    assert(vi[v].live && vi[v].used!=g_tbc_sub);vi[v].used=g_tbc_sub;
    assert(vi[v].n==n&&vi[v].fmt==f);
    uint8_t *p=mem[bufs[vi[v].b].mem]+vi[v].off;
    assert(*p==(uint8_t)a&&p[n-1]==(uint8_t)a);
    return v;
}
static uint64_t rng=0x73901abdf44ef531ull;
static uint64_t rand64(void){rng^=rng<<13;rng^=rng>>7;rng^=rng<<17;return rng;}
static void invariant(vs_arena *p) {
    if (!p->buf) return;
    assert(!p->failed && p->count<=VS_ENTRIES && p->nf<=VS_ENTRIES+1);
    // Every occupied/free byte is represented exactly once.
    static unsigned char bitmap[VS_BYTES/64];
    memset(bitmap,0,sizeof bitmap);
    uint64_t used=0,avail=0;
    for(unsigned i=0;i<p->count;i++){
        vs_entry *e=&p->e[i];
        assert(vi[e->view].live && vi[e->view].off==e->off);
        assert(e->off%64==0 && e->span%64==0 && e->off+e->span<=VS_BYTES);
        for(uint64_t j=e->off/64;j<(e->off+e->span)/64;j++)assert(!bitmap[j]++);
        used+=e->span;
    }
    for(unsigned i=0;i<p->nf;i++){
        vs_span a=p->free_span[i];assert(a.off%64==0&&a.len%64==0&&a.len>0&&a.off+a.len<=VS_BYTES);
        for(uint64_t j=a.off/64;j<(a.off+a.len)/64;j++)assert(!bitmap[j]++);
        avail+=a.len;
    }
    assert(used==p->used&&used+avail==VS_BYTES);
}
int main(void){
    // All allocation errors clean up, and do not become live arenas.
    for(int i=1;i<=5;i++){
        vs_arena p={0};failing=i;assert(!vs_make(&p)&&p.failed&&!p.buf);
    }
    failing=0;reqsize=4u<<20;vs_arena p={0};assert(!vs_make(&p)&&p.failed);reqsize=2u<<20;
    // Explicit overlap/fence guard: a host-only completion cannot unlock native memory.
    VkBufferView a=take(0x123,4096,98,10);assert(a);
    VkBufferView b=take(0x124,4096,98,10);assert(b&&a!=b);
    assert(mem[bufs[vi[a].b].mem][vi[a].off]==0x23);
    g_tbc_sub++;done=10;real=9;assert(!take(5,4096,98,11));
    assert(mem[bufs[vi[a].b].mem][vi[a].off]==0x23);
    g_tbc_sub++;real=10;queryfail=1;assert(!take(5,4096,98,11));queryfail=0;
    g_tbc_sub++;VkBufferView reused=take(0x125,4096,98,11);assert(reused==b||reused==a);
    g_tbc_sub++;done=real=11;readfail=1;assert(!take(17,4096,98,12));readfail=0;
    // Fill one arena and abruptly change the keys. The new workload
    // cannot get a view until cold capacity is reclaimed; blocked slots
    // must not advance the maintenance clock or destroy live views.
    g_slot=7;g_tbc_sub++;done=real=20;
    for(unsigned i=0;i<VS_ENTRIES;i++)assert(take(i,64,98,21));
    assert(!take(999,64,98,21));
    invariant(&g_vs[7]);
    uint64_t before=g_vs_reclaimed;
    for(unsigned i=0;i<12;i++){
        g_tbc_sub++;done=21;real=20;
        assert(!take(8,512,99,22));
        assert(g_vs_reclaimed==before);
    }
    for(unsigned i=0;i<12;i++){
        g_tbc_sub++;done=real=100+i*2;
        for(unsigned j=0;j<128;j++)take(j,512,99,101+i*2);
        invariant(&g_vs[7]);
    }
    assert(g_vs_reclaimed>=before+VS_ENTRIES);
    g_tbc_sub++;done=real=130;
    for(unsigned i=0;i<128;i++)assert(take(i,512,99,131));
    invariant(&g_vs[7]);
    printf("COLD_CAPACITY_RECOVERY_PASS reclaimed=%llu; BOTH_FENCES_BLOCK_RECLAIM_PASS\n",(unsigned long long)(g_vs_reclaimed-before));
    // Random workloads: all addresses different, only same format/length can share a view after retirement.
    unsigned successes=0,fallback=0; uint64_t f=140;
    for(unsigned sub=0;sub<8000;++sub){
        g_tbc_sub++;g_slot=sub%8;
        uint64_t previous=g_vs[g_slot].fence;
        done=real=f;
        int block=previous&&sub%13==0;
        if(block) real=previous-1;
        for(unsigned i=0;i<56;++i){
            uint64_t n=(1+(rand64()%24))*256;
            VkFormat fmt=(VkFormat)(1+rand64()%6);
            VkBufferView v=take(rand64(),n,fmt,f+1);
            if(block)assert(!v);
            if(v)successes++;else fallback++;
        }
        assert(g_vs[g_slot].used<=VS_BYTES);
        assert(g_vs[g_slot].count<=VS_ENTRIES);
        if (sub%31==0) invariant(&g_vs[g_slot]);
        f+=2;
    }
    g_vs_on=0;g_tbc_sub++;assert(!take(4,4096,98,f));
    g_vs_on=1;g_vs_wrap=1;assert(!take(4,4096,98,f));
    assert(g_vs_reuse>100000&&successes>100000&&fallback>0&&g_vs_blocked>0&&g_vs_reclaimed>0);
    printf("VGPU_RANDOM_BINDINGS=%u PASS; VIEWS_CREATED=%llu REUSED=%llu FALLBACK=%u BLOCKED=%llu; FAILED_ALLOC_CLEANUP_PASS\n",8000*56,(unsigned long long)g_vs_create,(unsigned long long)g_vs_reuse,fallback,(unsigned long long)g_vs_blocked);
    for(unsigned i=1;i<=mems;i++)free(mem[i]);
}
