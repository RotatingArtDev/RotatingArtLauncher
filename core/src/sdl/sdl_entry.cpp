#include "logger.hpp"

/**
 * @brief SDL 主函数入口点
 */
__attribute__((visibility("default"))) int SDL_main(int argc, char* argv[]) {
    // Obsolete function
    LOGE("SDL_main is obsolete. Use GameActivity.runMain instead.");
    return -1;
}
