/* Host079: virtual GPU arena with retirement-gated cold-view reclamation.
 * Preserve the original CPU snapshot semantics; recycle Vulkan descriptors
 * only after host AND physical timeline retirement. No additional device
 * memory, no new waits, no reuse within the active submission. */
enum { VS_BYTES = 2u << 20, VS_GROUPS = 1024, VS_ENTRIES = 384,
       VS_MAX_RANGE = 64u << 10, VS_COLD = 4, VS_PERIOD = 4 };
typedef struct {
    VkDeviceSize off, span, size;
    VkBufferView view;
    uint64_t touched;
    VkFormat fmt;
    unsigned next;
} vs_entry;
typedef struct {
    VkDeviceSize size;
    VkFormat fmt;
    unsigned head, next;
    uint64_t epoch;
} vs_group;
typedef struct { VkDeviceSize off, len; } vs_span;
typedef struct {
    VkBuffer buf; VkDeviceMemory mem; uint8_t *ptr;
    VkDeviceSize used, alignment;
    uint64_t seen, fence, cycle;
    int active, failed, pressure;
    unsigned count, nf;
    vs_entry e[VS_ENTRIES];
    vs_group g[VS_GROUPS];
    vs_span free_span[VS_ENTRIES+1];
} vs_arena;
static vs_arena g_vs[NSLOT];
static int g_vs_on = 1, g_vs_wrap;
static int vs_make(vs_arena *p) {
    VkBufferCreateInfo bi = {VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO,
        .size = VS_BYTES, .usage = VK_BUFFER_USAGE_UNIFORM_TEXEL_BUFFER_BIT,
        .sharingMode = VK_SHARING_MODE_EXCLUSIVE};
    VkBuffer b = VK_NULL_HANDLE; VkDeviceMemory m = VK_NULL_HANDLE;
    void *map = NULL;
    if (vk.vkCreateBuffer(V.dev, &bi, NULL, &b)) goto fail;
    VkMemoryRequirements req;
    vk.vkGetBufferMemoryRequirements(V.dev, b, &req);
    /* Keep the actual allocation budget bounded even on unusual drivers. */
    if (req.size < VS_BYTES || req.size > (3u << 20)) goto fail;
    VkMemoryPropertyFlags hv = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
                               VK_MEMORY_PROPERTY_HOST_COHERENT_BIT;
    uint32_t type = vka_mem_type(req.memoryTypeBits, hv | VK_MEMORY_PROPERTY_HOST_CACHED_BIT, 0);
    if (type == UINT32_MAX) type = vka_mem_type(req.memoryTypeBits, hv, 0);
    if (type == UINT32_MAX) goto fail;
    VkMemoryAllocateInfo ai = {VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO,
        .allocationSize = req.size, .memoryTypeIndex = type};
    if (vk.vkAllocateMemory(V.dev, &ai, NULL, &m)) goto fail;
    if (vk.vkBindBufferMemory(V.dev, b, m, 0)) goto fail;
    if (vk.vkMapMemory(V.dev, m, 0, VK_WHOLE_SIZE, 0, &map) || !map) goto fail;
    p->buf = b; p->mem = m; p->ptr = map;
    p->nf = 1; p->free_span[0] = (vs_span){0, VS_BYTES};
    vka_mem_grew(req.size);
    return 1;
fail:
    if (map) vk.vkUnmapMemory(V.dev, m);
    if (b) vk.vkDestroyBuffer(V.dev, b, NULL);
    if (m) vk.vkFreeMemory(V.dev, m, NULL);
    p->failed = 1;
    return 0;
}
/* A lookup alone never inserts a group. Capacity/driver failures cannot
 * leave permanent empty hash entries. The full bounded probe guarantees
 * rebuilding at most 384 keys into 1024 slots even with collisions. */
static vs_group *vs_group_for(vs_arena *p, VkDeviceSize n, VkFormat f) {
    uint64_t h = n ^ ((uint64_t)(uint32_t)f << 32);
    h ^= h >> 30; h *= UINT64_C(0xbf58476d1ce4e5b9);
    h ^= h >> 27; h *= UINT64_C(0x94d049bb133111eb);
    h ^= h >> 31;
    for (unsigned i = 0; i < VS_GROUPS; ++i) {
        vs_group *g = &p->g[((unsigned)h + i) & (VS_GROUPS - 1)];
        if (!g->size || (g->size == n && g->fmt == f)) return g;
    }
    return NULL;
}
static int vs_order(const void *a, const void *b) {
    VkDeviceSize x=((const vs_entry *)a)->off, y=((const vs_entry *)b)->off;
    return (x > y) - (x < y);
}
/* Called exclusively for a fresh, retired arena; never during reuse
 * within the same submission. Keep hot handles and their storage. */
static void vs_reclaim(vs_arena *p) {
    if (!p->pressure || p->cycle % VS_PERIOD || !vk.vkDestroyBufferView) return;
    p->pressure = 0;
    unsigned kept=0;
    for (unsigned i=0;i<p->count;++i) {
        vs_entry *e=&p->e[i];
        if (p->cycle - e->touched >= VS_COLD) {
            vk.vkDestroyBufferView(V.dev, e->view, NULL);
            ++g_vs_reclaimed;
        } else {
            if (kept!=i) p->e[kept]=*e;
            ++kept;
        }
    }
    if (kept==p->count) return;
    p->count=kept;
    qsort(p->e,kept,sizeof p->e[0],vs_order);
    memset(p->g,0,sizeof p->g);
    p->nf=0; p->used=0;
    VkDeviceSize pos=0;
    for (unsigned i=0;i<kept;++i) {
        vs_entry *e=&p->e[i];
        /* This invariant is ensured by the allocation path; fail closed
         * instead of returning an overlapping span if it is ever broken. */
        if (e->off<pos || e->off>VS_BYTES || e->span>VS_BYTES-e->off) {
            p->failed=1; return;
        }
        if (e->off>pos) p->free_span[p->nf++]=(vs_span){pos,e->off-pos};
        pos=e->off+e->span; p->used+=e->span;
        vs_group *g=vs_group_for(p,e->size,e->fmt);
        if (!g) { p->failed=1; return; }
        g->size=e->size; g->fmt=e->fmt;
        e->next=g->head; g->head=i+1;
    }
    if (pos<VS_BYTES) p->free_span[p->nf++]=(vs_span){pos,VS_BYTES-pos};
}
static int vs_begin(vs_arena *p) {
    if (p->seen == g_tbc_sub) return p->active;
    p->seen = g_tbc_sub; p->active = 0;
    if (p->failed || vka_hung() || !V.tl || !vk.vkGetSemaphoreCounterValue) return 0;
    if (p->fence) {
        uint64_t real = 0;
        if (vka_done() < p->fence ||
            vk.vkGetSemaphoreCounterValue(V.dev, V.tl, &real) || real < p->fence) {
            ++g_vs_blocked; return 0;
        }
    }
    if (!p->buf && !vs_make(p)) return 0;
    if (++p->cycle==0) {p->failed=1; return 0;}
    vs_reclaim(p);
    p->active = !p->failed;
    return p->active;
}
/* Best fit among the bounded free gaps, only on new view creation.
 * All spans are aligned to the immutable per-device alignment. */
static int vs_gap(vs_arena *p,VkDeviceSize span) {
    int best=-1;
    for (unsigned i=0;i<p->nf;++i) {
        VkDeviceSize len=p->free_span[i].len;
        if (span<=len && (best<0 || len<p->free_span[best].len)) {
            best=(int)i;
            if (len==span) break;
        }
    }
    return best;
}
static VkBufferView vs_take(uint64_t addr, VkDeviceSize n, VkFormat f,
                             VkDeviceSize al, uint64_t fence) {
    if (!g_vs_on || g_vs_wrap || !n || n > VS_MAX_RANGE || !al ||
        al>VS_BYTES || (al & (al-1)) || !fence) return VK_NULL_HANDLE;
    vs_arena *p = &g_vs[g_slot];
    if (!vs_begin(p)) return VK_NULL_HANDLE;
    if (!p->alignment) p->alignment=al;
    if (p->alignment!=al) return VK_NULL_HANDLE;
    vs_group *g = vs_group_for(p, n, f);
    if (!g) { p->pressure=1; ++g_vs_noentry; return VK_NULL_HANDLE; }
    if (g->epoch != g_tbc_sub) { g->epoch = g_tbc_sub; g->next = g->head; }
    vs_entry *e;
    int reused = !!g->next;
    if (reused) {
        e = &p->e[g->next - 1];
        g->next = e->next;
    } else {
        if (p->count >= VS_ENTRIES) { p->pressure=1; ++g_vs_noentry; return VK_NULL_HANDLE; }
        VkDeviceSize span=(n+al-1)/al*al;
        int k=vs_gap(p,span);
        if (k<0) { p->pressure=1; ++g_vs_nospace; return VK_NULL_HANDLE; }
        VkDeviceSize off=p->free_span[k].off;
        VkBufferViewCreateInfo ci = {VK_STRUCTURE_TYPE_BUFFER_VIEW_CREATE_INFO,
            .buffer = p->buf, .format = f, .offset = off, .range = n};
        VkBufferView v = VK_NULL_HANDLE;
        if (vk.vkCreateBufferView(V.dev, &ci, NULL, &v) || !v) {
            ++g_vs_viewfail; return VK_NULL_HANDLE;
        }
        p->free_span[k].off+=span;
        p->free_span[k].len-=span;
        if (!p->free_span[k].len) p->free_span[k]=p->free_span[--p->nf];
        e = &p->e[p->count++];
        *e = (vs_entry){.off=off,.span=span,.size=n,.view=v,.fmt=f,.next=g->head};
        g->size=n; g->fmt=f; g->head=p->count;
        p->used += span;
        ++g_vs_create;
    }
    e->touched=p->cycle;
    /* Preserve Host077: always recopy the data into this snapshot.
     * Failed reads consume a reservation until the next submission. */
    void *dst = p->ptr + e->off;
    if (!vka_tex_gw_read(addr, n, dst) && !cpu_read(addr, dst, (size_t)n)) return VK_NULL_HANDLE;
    if (fence > p->fence) p->fence = fence;
    if (reused) ++g_vs_reuse;
    return e->view;
}

