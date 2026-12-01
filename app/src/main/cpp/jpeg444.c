#include <jni.h>
#include <android/bitmap.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <setjmp.h>
#include <jpeglib.h>

struct safe_error {
    struct jpeg_error_mgr base;
    jmp_buf jump;
};
struct encode_state {
    struct jpeg_compress_struct jpeg;
    struct safe_error error;
    FILE *file;
    void *pixels;
    int locked;
    int success;
};
static void jpeg_failure(j_common_ptr cinfo) {
    struct safe_error *err = (struct safe_error *)cinfo->err;
    longjmp(err->jump, 1);
}
JNIEXPORT jboolean JNICALL
Java_com_statuslab_app_Jpeg444_encodeNative(JNIEnv *env, jobject self, jobject bitmap,
                                          jstring path, jint quality) {
    (void)self;
    if (!bitmap || !path || quality < 80 || quality > 100) return JNI_FALSE;
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        info.width < 1 || info.height < 1 || info.width > 4096 || info.height > 4096 ||
        info.stride < info.width * 4U) return JNI_FALSE;
    const char *name = (*env)->GetStringUTFChars(env, path, NULL);
    if (!name) return JNI_FALSE;
    struct encode_state *s = calloc(1, sizeof(*s));
    if (!s) {
        (*env)->ReleaseStringUTFChars(env, path, name);
        return JNI_FALSE;
    }
    s->jpeg.err = jpeg_std_error(&s->error.base);
    s->error.base.error_exit = jpeg_failure;
    if (setjmp(s->error.jump) == 0) {
        s->file = fopen(name, "wb");
        if (s->file && AndroidBitmap_lockPixels(env, bitmap, &s->pixels) == ANDROID_BITMAP_RESULT_SUCCESS) {
            s->locked = 1;
            jpeg_create_compress(&s->jpeg);
            jpeg_stdio_dest(&s->jpeg, s->file);
            s->jpeg.image_width = info.width;
            s->jpeg.image_height = info.height;
            s->jpeg.input_components = 4;
            s->jpeg.in_color_space = JCS_EXT_RGBA;
            jpeg_set_defaults(&s->jpeg);
            jpeg_set_quality(&s->jpeg, quality, TRUE);
            for (int i = 0; i < s->jpeg.num_components; ++i) {
                s->jpeg.comp_info[i].h_samp_factor = 1;
                s->jpeg.comp_info[i].v_samp_factor = 1;
            }
            s->jpeg.optimize_coding = TRUE;
            s->jpeg.dct_method = JDCT_ISLOW;
            jpeg_start_compress(&s->jpeg, TRUE);
            while (s->jpeg.next_scanline < s->jpeg.image_height) {
                JSAMPROW row = (JSAMPROW)((uint8_t *)s->pixels +
                    (size_t)s->jpeg.next_scanline * info.stride);
                if (jpeg_write_scanlines(&s->jpeg, &row, 1) != 1) goto cleanup;
            }
            jpeg_finish_compress(&s->jpeg);
            s->success = !ferror(s->file);
        }
    }
cleanup:
    if (s->jpeg.mem) jpeg_destroy_compress(&s->jpeg);
    if (s->locked) AndroidBitmap_unlockPixels(env, bitmap);
    if (s->file && fclose(s->file) != 0) s->success = 0;
    int success = s->success;
    free(s);
    (*env)->ReleaseStringUTFChars(env, path, name);
    return success ? JNI_TRUE : JNI_FALSE;
}
