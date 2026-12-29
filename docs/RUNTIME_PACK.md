# Create and import a runtime package

In **Settings → Runtime → CoreCLR → Manage versions → +**, select a ZIP and review its manifest. Only import trusted packages: publisher details are self-reported, not a signature. Manual imports never overwrite a version. Automatic selection may start using a newer import.

The ZIP must contain exactly two files at its root: a UTF-8 `runtime.json` (up to 64 KiB, only `author` is optional) and `runtime.tar.xz`. Preview reads only the manifest; installation streams the payload. Currently only Android ARM64 CoreCLR is supported. Put the complete runtime at the TAR root, not just the key libraries shown below. Both version directories must match `version`.

```json
{
  "schemaVersion": 1,
  "type": "CORECLR",
  "version": "10.0.16",
  "abi": "arm64-v8a",
  "name": ".NET 10 Runtime",
  "author": "Example"
}
```

```text
runtime.json
runtime.tar.xz
  host/fxr/10.0.16/libhostfxr.so
  shared/Microsoft.NETCore.App/10.0.16/
    libcoreclr.so
    libclrjit.so
    libhostpolicy.so
    libSystem.Native.so
    libSystem.Security.Cryptography.Native.Android.so
    ...
```

With the complete runtime in a local `runtime/` directory next to `runtime.json`:

```sh
tar -cJf runtime.tar.xz -C runtime .
zip -0 my-runtime.zip runtime.json runtime.tar.xz
```

`-0` stores the files without recompressing XZ. Do not add a wrapper directory, links or multiple versions in the TAR. The TAR stream is limited to 1 GiB and 16,384 entries. Bare TAR.XZ and manifest-free ZIP archives are not accepted.
