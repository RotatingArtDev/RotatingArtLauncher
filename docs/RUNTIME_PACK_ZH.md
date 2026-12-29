# 自制和导入运行时包

在 **设置 → 运行时 → CoreCLR → 版本管理 → +** 选择 ZIP，核对清单后确认导入。只安装可信来源的包：作者信息由制包者填写，并非数字签名。手动导入不会覆盖同版本；使用自动选择时，新版本可能成为默认运行时。

ZIP 根目录只放两个文件： UTF-8 编码的 `runtime.json`（最多 64 KiB，只有 `author` 可省略）和 `runtime.tar.xz`。预览只读清单，确认后流式解压正文。当前只支持 Android ARM64 CoreCLR。将完整运行时放入 TAR 根目录，不要只复制下列关键库；两个版本目录必须与 `version` 一致。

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

假设完整运行时位于本地 `runtime/` 目录，`runtime.json` 与它同级：

```sh
tar -cJf runtime.tar.xz -C runtime .
zip -0 my-runtime.zip runtime.json runtime.tar.xz
```

`-0` 表示外层 ZIP 只存储，不重复压缩。TAR 内不要套外层目录、添加链接或混装多个版本。TAR 流最多 1 GiB、16,384 个条目。不接受裸 TAR.XZ 或无清单的 ZIP。
