#include "error.hpp"

namespace dotnethost {

// dotnet/runtime: src/native/corehost/error_codes.h
const char* error_message(int32_t code) {
    switch (static_cast<uint32_t>(code)) {
        case 0x80008081: return "One of the specified arguments for the operation is invalid";
        case 0x80008082: return "There was a failure loading a dependent library";
        case 0x80008083: return "One of the dependent libraries is missing";
        case 0x80008084: return "One of the dependent libraries is missing a required entry point";
        case 0x80008085: return "The location is not in the right place relative to other expected components";
        case 0x80008087: return "The coreclr library could not be found";
        case 0x80008088: return "The loaded coreclr library doesn't have one of the required entry points";
        case 0x80008089: return "The call to coreclr_initialize failed";
        case 0x8000808a: return "The call to coreclr_execute_assembly failed";
        case 0x8000808b: return "Initialization of the hostpolicy dependency resolver failed";
        case 0x8000808c: return "Resolution of dependencies in hostpolicy failed";
        case 0x8000808d: return "Failure to determine the location of the current executable";
        case 0x8000808e: return "Initialization of the hostpolicy library failed";
        case 0x80008091: return "Failure to find the requested SDK";
        case 0x80008092: return "Arguments to hostpolicy are invalid";
        case 0x80008093: return "The .runtimeconfig.json file is invalid";
        case 0x80008094: return "The application is missing or not runnable";
        case 0x80008095: return "apphost failed to determine which application to run";
        case 0x80008096: return "It was not possible to find a compatible framework version";
        case 0x80008097: return "hostpolicy could not calculate the NATIVE_DLL_SEARCH_DIRECTORIES";
        case 0x80008098: return "The buffer specified to an API is not big enough to fit the requested value";
        case 0x80008099: return "corehost_main_with_output_buffer was called with an unsupported host command";
        case 0x8000809a: return "The imprinted application path doesn't exist";
        case 0x8000809b: return "hostfxr_resolve_sdk2 failed to find a matching SDK";
        case 0x8000809c: return "There were two framework references to the same framework which were not compatible";
        case 0x8000809e: return "Error reading the bundle footer metadata from a single-file apphost";
        case 0x8000809f: return "Error extracting single-file apphost bundle";
        case 0x800080a0: return "Error reading or writing files during single-file apphost bundle extraction";
        case 0x800080a1: return "The .runtimeconfig.json contains a runtime property which is also produced by the hosting layer";
        case 0x800080a2: return "Feature which requires certain version of the hosting layer binaries was used on a version which doesn't support it";
        case 0x800080a3: return "The current state is incompatible with the requested operation";
        case 0x800080a4: return "Property requested by hostfxr_get_runtime_property_value doesn't exist";
        case 0x800080a5: return "The component being initialized requires framework which is not available or incompatible";
        case 0x800080a6: return "Requesting the given delegate type using the given context is currently not supported";
        case 0x800080a7: return "Managed feature support for native hosting is disabled";
        default: return nullptr;
    }
}

} // namespace dotnethost
