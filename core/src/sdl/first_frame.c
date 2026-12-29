#include "../../libs/SDL/src/video/SDL_egl_c.h"
#include "SDL_system.h"
#include "first_frame.h"

/* Matches GameActivity.COMMAND_FIRST_FRAME. */
#define COMMAND_FIRST_FRAME 0x8001

void RAL_NotifyFramePresented(void)
{
    /* Both the SDL EGL swap and RAL OSMesa callback hold Android_ActivityMutex.
     * Each game runs in its own process, including across Surface recreation. */
    static SDL_bool sent = SDL_FALSE;
    if (!sent && SDL_AndroidSendMessage(COMMAND_FIRST_FRAME, 0) == 0) {
        sent = SDL_TRUE;
    }
}

extern int __real_SDL_EGL_SwapBuffers(SDL_VideoDevice *device, EGLSurface surface);

int __wrap_SDL_EGL_SwapBuffers(SDL_VideoDevice *device, EGLSurface surface)
{
    const int result = __real_SDL_EGL_SwapBuffers(device, surface);
    if (result == 0 && !device->egl_data->is_offscreen) {
        RAL_NotifyFramePresented();
    }
    return result;
}
