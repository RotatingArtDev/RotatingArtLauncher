using HarmonyLib;
using System;
using System.IO;
using System.Linq;
using System.Reflection;

namespace EverestMiniInstallerPatch;

internal static class Patcher
{
    public static void Initialize()
    {
        var installer = AppDomain.CurrentDomain.GetAssemblies()
            .FirstOrDefault(assembly => assembly.GetName().Name == "MiniInstaller");
        if (installer != null)
            Apply(installer);
        else
            AppDomain.CurrentDomain.AssemblyLoad += OnAssemblyLoaded;
    }

    private static void OnAssemblyLoaded(object? sender, AssemblyLoadEventArgs args)
    {
        if (args.LoadedAssembly.GetName().Name != "MiniInstaller") return;
        AppDomain.CurrentDomain.AssemblyLoad -= OnAssemblyLoaded;
        Apply(args.LoadedAssembly);
    }

    private static void Apply(Assembly installer)
    {
        var harmony = new Harmony("com.ralaunch.everest.miniinstaller.patch");
        void Prefix(Type type, string method, string prefix)
        {
            var target = AccessTools.Method(type, method) ?? throw new MissingMethodException(type.FullName, method);
            harmony.Patch(target, prefix: new HarmonyMethod(typeof(Patcher), prefix));
        }

        // 保留上游的备份、文件迁移、重建逻辑，只跳过桌面版专用的两个操作。
        Prefix(installer.GetType("MiniInstaller.InGameUpdaterHelper", true)!, "StartGame", nameof(SkipDesktopLaunch));
        Prefix(installer.GetType("MiniInstaller.BackUp", true)!, "CreateBackupSymlinks", nameof(SkipBackupLinks));
        Prefix(typeof(File), nameof(File.CreateSymbolicLink), nameof(CopyLinkedFile));
        Console.WriteLine("[EverestMiniInstallerPatch] Android patches applied");
    }

    private static bool SkipDesktopLaunch()
    {
        Console.WriteLine("[EverestMiniInstallerPatch] Update complete; returning to launcher");
        return false;
    }

    // orig 仅供 MiniInstaller 读取，不需要从中启动原版或链接 Content、Saves。
    private static bool SkipBackupLinks() => false;

    // Android 外部存储不支持软链接。复制实际文件以保留原生库的别名。
    private static bool CopyLinkedFile(string path, string pathToTarget, ref FileSystemInfo __result)
    {
        var destination = new FileInfo(path);
        var source = Path.GetFullPath(pathToTarget, destination.DirectoryName!);
        File.Copy(source, destination.FullName, overwrite: true);
        __result = destination;
        return false;
    }
}
