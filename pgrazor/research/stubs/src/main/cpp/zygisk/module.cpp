// Tier B Zygisk module surface (stub). Not part of the Python/CMake product build.
#include <cstdint>

namespace pgrazor::zygisk {

bool on_load() {
    return false; // TODO: resolve game process and install RootedHooks dispatch
}

void pre_app_specialize(int uid, const char* process_name, bool is_system_server) {
    (void)uid;
    (void)process_name;
    (void)is_system_server;
    // TODO: deny non-game processes early
}

void post_app_specialize(int uid, const char* process_name) {
    (void)uid;
    (void)process_name;
    // TODO: install ART hooks and companion transport
}

void on_unload() {
    // TODO: remove hooks in reverse order
}

} // namespace pgrazor::zygisk
