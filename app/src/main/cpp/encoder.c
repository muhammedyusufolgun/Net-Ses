#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include "lame.h"
JNIEXPORT jlong JNICALL Java_com_olgun_netses_Mp3Recorder_open(JNIEnv* e,jclass c){lame_t l=lame_init();if(!l)return 0;lame_set_in_samplerate(l,48000);lame_set_num_channels(l,1);lame_set_mode(l,MONO);lame_set_brate(l,192);lame_set_quality(l,0);lame_set_bWriteVbrTag(l,0);if(lame_init_params(l)<0){lame_close(l);return 0;}return (jlong)(intptr_t)l;}
JNIEXPORT jbyteArray JNICALL Java_com_olgun_netses_Mp3Recorder_encode(JNIEnv* e,jclass c,jlong h,jshortArray a){int n=(*e)->GetArrayLength(e,a),cap=n*2+7200;unsigned char* b=malloc(cap);if(!b)return NULL;jshort* s=(*e)->GetShortArrayElements(e,a,0);if(!s){free(b);return NULL;}int k=lame_encode_buffer((lame_t)(intptr_t)h,s,s,n,b,cap);(*e)->ReleaseShortArrayElements(e,a,s,JNI_ABORT);jbyteArray out=NULL;if(k>=0){out=(*e)->NewByteArray(e,k);if(out)(*e)->SetByteArrayRegion(e,out,0,k,(jbyte*)b);}free(b);return out;}
JNIEXPORT jbyteArray JNICALL Java_com_olgun_netses_Mp3Recorder_finish(JNIEnv* e,jclass c,jlong h){unsigned char b[7200];lame_t l=(lame_t)(intptr_t)h;int k=lame_encode_flush(l,b,sizeof(b));lame_close(l);if(k<0)return NULL;jbyteArray out=(*e)->NewByteArray(e,k);if(out)(*e)->SetByteArrayRegion(e,out,0,k,(jbyte*)b);return out;}

