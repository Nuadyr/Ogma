#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <ctype.h>
#include "epson-protocol.h"
#include "epson-escpr-api.h"
#include "epson-escpr-mem.h"
#include "epson-escpr-services.h"
#include "linux_cmn.h"
#include "externs.inc"
EPS_ERR_CODE SetupJobAttrib(const EPS_JOB_ATTRIB*);
EPS_ERR_CODE SendStartJob(EPS_BOOL);
EPS_ERR_CODE PrintBand(const EPS_UINT8*, EPS_UINT32, EPS_UINT32*);
extern EPS_JOB_FUNCS jobFnc;
#include "helpers.inc"
/* Built with EPS_FILTER, the library writes printer data to stdout. */
int xp_start(const char *out, int mono, int *w, int *h) {
    EPS_JOB_ATTRIB a;
    if (!freopen(out, "wb", stdout)) return -1;
    memset(&a, 0, sizeof a);
    a.mediaSizeIdx = EPS_MSID_A4; a.mediaTypeIdx = EPS_MTID_PLAIN;
    a.printLayout = EPS_MLID_BORDERS; a.printQuality = EPS_MQID_NORMAL;
    a.inputResolution = EPS_IR_360X360; a.paperSource = EPS_MPID_AUTO;
    a.colorMode = mono ? EPS_CM_MONOCHROME : EPS_CM_COLOR;
    a.colorPlane = EPS_CP_FULLCOLOR; a.apfAutoCorrect = EPS_APF_ACT_STANDARD;
    a.duplex = EPS_DUPLEX_NONE; a.copies = 1;
    epsInitLib(); epsInitJob();
    int e = SetupJobAttrib(&a); if (e) return e;
    epsInitVariable();
    printJob.printer->protocol = EPS_PROTOCOL_LPR;
    prtSetupJobFunctions(printJob.printer, &jobFnc);
    e = SendStartJob(FALSE); if (e) return e;
    printJob.jobStatus = EPS_STATUS_ESTABLISHED;
    *w = printJob.printableAreaWidth; *h = printJob.printableAreaHeight;
    return 0;
}
int xp_page(int n) { printJob.verticalOffset = 0; return epsStartPage(NULL, n); }
int xp_row(const unsigned char *rgb, int w) { EPS_UINT32 n = 1; return PrintBand(rgb, ((w * 24 + 31) / 32) * 4, &n); }
int xp_end_page(void) { return epsEndPage(0); }
int xp_end(void) { int e = epsEndJob(); fflush(stdout); return e; }
#define J(r, n) JNIEXPORT r JNICALL Java_io_github_nuadyr_ogma_Escpr_##n
J(jintArray, start)(JNIEnv *env, jobject o, jstring path, jboolean mono) {
    const char *p = (*env)->GetStringUTFChars(env, path, 0);
    int v[3] = {0};
    v[0] = xp_start(p, mono, &v[1], &v[2]);
    (*env)->ReleaseStringUTFChars(env, path, p);
    jintArray r = (*env)->NewIntArray(env, 3);
    (*env)->SetIntArrayRegion(env, r, 0, 3, v);
    return r;
}
J(jint, page)(JNIEnv *env, jobject o, jint n) { return xp_page(n); }
J(jint, row)(JNIEnv *env, jobject o, jbyteArray a, jint w) {
    jbyte *b = (*env)->GetByteArrayElements(env, a, 0);
    int e = xp_row((unsigned char *)b, w);
    (*env)->ReleaseByteArrayElements(env, a, b, JNI_ABORT);
    return e;
}
J(jint, endPage)(JNIEnv *env, jobject o) { return xp_end_page(); }
J(jint, end)(JNIEnv *env, jobject o) { return xp_end(); }
