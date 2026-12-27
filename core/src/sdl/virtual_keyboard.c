#include <jni.h>
#include "../../libs/SDL/src/events/SDL_keyboard_c.h"

JNIEXPORT void JNICALL
Java_com_app_ralaunch_utils_controls_bridges_SDLInputBridge_nativeSendScancode(
        JNIEnv *env, jobject bridge, jint scancode, jboolean pressed) {
    if (scancode > SDL_SCANCODE_UNKNOWN && scancode < SDL_NUM_SCANCODES) {
        SDL_SendKeyboardKey(pressed ? SDL_PRESSED : SDL_RELEASED, (SDL_Scancode)scancode);
    }
}
