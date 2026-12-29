set(SDL_VIDEO_OPENGL     ON CACHE BOOL "" FORCE)
set(SDL_VIDEO_OPENGL_ES ON CACHE BOOL "" FORCE)
set(SDL_VIDEO_OPENGL_EGL ON CACHE BOOL "" FORCE)
set(SDL_OPENGLES        ON CACHE BOOL "" FORCE)

add_compile_definitions(SDL_VIDEO_OPENGL_GL4ES)
# RAL: SDL's own source globs already include its RAL_*.c adapters.
# Only launcher-owned adapters outside the submodule need target_sources below.
add_subdirectory(${LIBS_DIR}/SDL)
# SDL_SendKeyboardKey is internal to SDL2; keep the virtual keyboard adapter in that target.
target_sources(SDL2 PRIVATE
        ${CMAKE_SOURCE_DIR}/src/sdl/virtual_keyboard.c
        ${CMAKE_SOURCE_DIR}/src/sdl/first_frame.c)
# Intercept the Android driver's EGL swap without patching the SDL submodule.
target_link_options(SDL2 PRIVATE LINKER:--wrap=SDL_EGL_SwapBuffers)
