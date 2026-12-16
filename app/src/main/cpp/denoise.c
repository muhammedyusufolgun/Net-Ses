#include <jni.h>
#include <stdint.h>
#include <math.h>
#include "rnnoise.h"

JNIEXPORT jlong JNICALL Java_com_olgun_netses_NeuralCleaner_create(JNIEnv *env, jclass cls) {
    (void)env; (void)cls;
    if (rnnoise_get_frame_size() != 480) return 0;
    return (jlong)(intptr_t)rnnoise_create(NULL);
}
JNIEXPORT void JNICALL Java_com_olgun_netses_NeuralCleaner_destroy(JNIEnv *env, jclass cls, jlong ptr) {
    (void)env; (void)cls;
    if (ptr) rnnoise_destroy((DenoiseState *)(intptr_t)ptr);
}
JNIEXPORT jfloat JNICALL Java_com_olgun_netses_NeuralCleaner_process(JNIEnv *env, jclass cls, jlong ptr, jshortArray in, jshortArray out) {
    (void)cls;
    if (!ptr || (*env)->GetArrayLength(env,in)!=480 || (*env)->GetArrayLength(env,out)!=480) return -1;
    jshort pcm[480]; float x[480], y[480];
    (*env)->GetShortArrayRegion(env,in,0,480,pcm);
    if ((*env)->ExceptionCheck(env)) return -1;
    for(int i=0;i<480;i++) x[i]=pcm[i];
    float vad=rnnoise_process_frame((DenoiseState *)(intptr_t)ptr,y,x);
    for(int i=0;i<480;i++) {
        float v=isfinite(y[i])?y[i]:0;
        pcm[i]=(jshort)lrintf(fmaxf(-32768,fminf(32767,v)));
    }
    (*env)->SetShortArrayRegion(env,out,0,480,pcm);
    return vad;
}
