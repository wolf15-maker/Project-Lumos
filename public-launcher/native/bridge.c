// SPDX-License-Identifier: MIT
#define _GNU_SOURCE
#include <jni.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdbool.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>
#include <fcntl.h>
#include "input_android.h"
#include "vk_android.h"

#define JNI_NAME(n) Java_org_projectlumos_publicedition_Bridge_##n
extern int nxhost_main(int argc,char **argv);
extern void nxhost_env_changed(void) __attribute__((weak));
static _Atomic int state;
static _Atomic int is_test;
static int window_ready; // protected by window_lock
static pthread_mutex_t window_lock=PTHREAD_MUTEX_INITIALIZER;
static ANativeWindow *window;

struct run {char *pack,*cwd,*log;char **env;int count,test;};
static char *copy(JNIEnv *e,jstring s){
    if(!s)return NULL;
    const char *p=(*e)->GetStringUTFChars(e,s,NULL);
    if(!p)return NULL;
    char *r=strdup(p);(*e)->ReleaseStringUTFChars(e,s,p);return r;
}
static void cleanup(struct run *r){
    if(!r)return;
    for(int i=0;i<r->count;i++)free(r->env[i]);
    free(r->env);free(r->pack);free(r->cwd);free(r->log);free(r);
}
static void *worker(void *arg){
    struct run *r=arg;
    int log=open(r->log,O_CREAT|O_WRONLY|O_TRUNC|O_CLOEXEC,0600);
    if(log<0){cleanup(r);atomic_store(&state,-2);return NULL;}
    if(dup2(log,STDOUT_FILENO)<0||dup2(log,STDERR_FILENO)<0){close(log);cleanup(r);atomic_store(&state,-2);return NULL;}
    close(log);setvbuf(stdout,NULL,_IOLBF,0);setvbuf(stderr,NULL,_IONBF,0);
    if(chdir(r->cwd)){fprintf(stderr,"[lumos] cwd error\n");cleanup(r);atomic_store(&state,-3);return NULL;}
    for(int i=0;i<r->count;i++){
        char *val=strchr(r->env[i],'=');
        if(!val){cleanup(r);atomic_store(&state,-3);return NULL;}
        *val++=0;
        if(setenv(r->env[i],val,1)){cleanup(r);atomic_store(&state,-3);return NULL;}
    }
    if(nxhost_env_changed)nxhost_env_changed();
    fprintf(stderr,"[lumos] Project Lumos Public 1.1.1; host ARM64; system Vulkan\n");
    pthread_mutex_lock(&window_lock);
    ANativeWindow *w=window;
    if(w)ANativeWindow_acquire(w);
    if(!r->test){window_ready=1;nxhost_set_window(w);}
    pthread_mutex_unlock(&window_lock);
    if(r->test){
        int rc=nxhost_vk_selftest(w,180);
        if(w)ANativeWindow_release(w);
        fprintf(stderr,"[lumos] Vulkan selftest rc=%d\n",rc);
        cleanup(r);atomic_store(&state,rc==0?2:-4);return NULL;
    }
    if(w)ANativeWindow_release(w);
    nxhost_touch_controls_enable(false);
    char *argv[]={"nxhost",r->pack,NULL};
    int rc=nxhost_main(2,argv);
    fprintf(stderr,"[lumos] nxhost_main returned %d\n",rc);
    cleanup(r);
    _exit(rc);
}
JNIEXPORT jint JNICALL JNI_NAME(start)(JNIEnv *e,jclass c,jobject surface,jstring pack,jobjectArray env,jstring log,jstring cwd,jboolean test){
    (void)c;
    int zero=0;
    if(!atomic_compare_exchange_strong(&state,&zero,1))return -1;
    atomic_store(&is_test,test);
    struct run *r=calloc(1,sizeof *r);if(!r){atomic_store(&state,-5);return -5;}
    r->pack=copy(e,pack);r->cwd=copy(e,cwd);r->log=copy(e,log);r->test=test;
    r->count=(*e)->GetArrayLength(e,env);
    if(r->count<0||r->count>64){r->count=0;goto failure;}
    r->env=calloc((size_t)r->count+1,sizeof *r->env);
    if(!r->pack||!r->cwd||!r->log||!r->env){if(!r->env)r->count=0;goto failure;}
    for(int i=0;i<r->count;i++){
        jstring s=(jstring)(*e)->GetObjectArrayElement(e,env,i);r->env[i]=copy(e,s);(*e)->DeleteLocalRef(e,s);if(!r->env[i])goto failure;
    }
    pthread_mutex_lock(&window_lock);window=surface?ANativeWindow_fromSurface(e,surface):NULL;pthread_mutex_unlock(&window_lock);
    if(!window)goto failure;
    pthread_attr_t a;pthread_attr_init(&a);pthread_attr_setstacksize(&a,8u<<20);
    pthread_t t;int err=pthread_create(&t,&a,worker,r);pthread_attr_destroy(&a);
    if(err)goto failure;
    pthread_detach(t);return 0;
failure:
    cleanup(r);
    pthread_mutex_lock(&window_lock);if(window){ANativeWindow_release(window);window=NULL;}pthread_mutex_unlock(&window_lock);
    atomic_store(&state,-5);return -5;
}
JNIEXPORT void JNICALL JNI_NAME(surface)(JNIEnv *e,jclass c,jobject surface){
    (void)c;if(atomic_load(&is_test))return;
    ANativeWindow *w=surface?ANativeWindow_fromSurface(e,surface):NULL;
    pthread_mutex_lock(&window_lock);if(window_ready)nxhost_set_window(w);if(window)ANativeWindow_release(window);window=w;pthread_mutex_unlock(&window_lock);
}
JNIEXPORT void JNICALL JNI_NAME(lifecycle)(JNIEnv *e,jclass c,jint event){(void)e;(void)c;if(!atomic_load(&is_test))nxhost_lifecycle(event);}
JNIEXPORT jint JNICALL JNI_NAME(status)(JNIEnv *e,jclass c){(void)e;(void)c;return atomic_load(&state);}
JNIEXPORT jfloat JNICALL JNI_NAME(fps)(JNIEnv *e,jclass c){(void)e;(void)c;float f[6]={0};return nxhost_fps(f,3)?f[0]:0;}
JNIEXPORT void JNICALL JNI_NAME(addDevice)(JNIEnv *e,jclass c,jint id,jstring name,jboolean labelled){(void)c;char *s=copy(e,name);nxhost_input_device_added(id,s,labelled);free(s);}
JNIEXPORT void JNICALL JNI_NAME(removeDevice)(JNIEnv *e,jclass c,jint id){(void)e;(void)c;nxhost_input_device_removed(id);}
JNIEXPORT jboolean JNICALL JNI_NAME(key)(JNIEnv *e,jclass c,jint id,jint key,jboolean down){(void)e;(void)c;return nxhost_input_key(id,key,down);}
JNIEXPORT jboolean JNICALL JNI_NAME(axes)(JNIEnv *e,jclass c,jint id,jintArray keys,jfloatArray values){
    (void)c;int n=(*e)->GetArrayLength(e,keys);if(n<0||n>64||n!=(*e)->GetArrayLength(e,values))return JNI_FALSE;
    jint k[64];jfloat v[64];(*e)->GetIntArrayRegion(e,keys,0,n,k);(*e)->GetFloatArrayRegion(e,values,0,n,v);
    return nxhost_input_axes(id,(const int *)k,v,n);
}
JNIEXPORT void JNICALL JNI_NAME(touch)(JNIEnv *e,jclass c,jint a,jint id,jfloat x,jfloat y){(void)e;(void)c;nxhost_input_touch(a,id,x,y);}
JNIEXPORT void JNICALL JNI_NAME(stop)(JNIEnv *e,jclass c){(void)e;(void)c;kill(getpid(),SIGTERM);}
