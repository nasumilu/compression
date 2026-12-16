const std = @import("std");

const TargetSpec = struct {
    query: std.Target.Query,
    dir_name: []const u8,
};

const targets = [_]TargetSpec{
    .{ .query = .{ .cpu_arch = .x86_64, .os_tag = .linux, .abi = .gnu }, .dir_name = "linux-x86_64" },
    .{ .query = .{ .cpu_arch = .aarch64, .os_tag = .linux, .abi = .gnu }, .dir_name = "linux-aarch64" },
    .{ .query = .{ .cpu_arch = .x86_64, .os_tag = .macos }, .dir_name = "macos-x86_64" },
    .{ .query = .{ .cpu_arch = .aarch64, .os_tag = .macos }, .dir_name = "macos-aarch64" },
    .{ .query = .{ .cpu_arch = .x86_64, .os_tag = .windows, .abi = .gnu }, .dir_name = "windows-x86_64" },
    .{ .query = .{ .cpu_arch = .aarch64, .os_tag = .windows, .abi = .gnu }, .dir_name = "windows-aarch64" },
};

pub fn build(b: *std.Build) void {
    const optimize = b.option(std.builtin.OptimizeMode, "optimize", "Prioritize performance, safety, or binary size") orelse .ReleaseFast;
    const io = b.graph.io;

    var c_files: std.ArrayList([]const u8) = .empty;
    const dirs = [_][]const u8{ "zstd/lib/common", "zstd/lib/compress", "zstd/lib/decompress" };
    for (dirs) |dir_path| {
        var dir = b.build_root.handle.openDir(io, dir_path, .{ .iterate = true }) catch @panic("Missing zstd submodule dir");
        defer dir.close(io);

        var it = dir.iterate();
        while (it.next(io) catch @panic("Failed to iterate dir")) |entry| {
            if (entry.kind == .file and std.mem.endsWith(u8, entry.name, ".c")) {
                c_files.append(b.allocator, b.fmt("{s}/{s}", .{ dir_path, entry.name })) catch @panic("OOM");
            }
        }
    }

    for (targets) |spec| {
        const resolved_target = b.resolveTargetQuery(spec.query);
        const is_win_x64 = (spec.query.os_tag == .windows and spec.query.cpu_arch == .x86_64);

        const mod = b.createModule(.{
            .target = resolved_target,
            .optimize = optimize,
            .link_libc = true,
        });

        mod.addCMacro("ZSTD_MULTITHREAD", "1");
        mod.addCMacro("ZSTD_DISABLE_ASM", "1");
        if (spec.query.os_tag == .windows) {
            mod.addCMacro("ZSTD_DLL_EXPORT", "1");
        }
        if (is_win_x64) {
            // Prevents ZSTD_FORCE_INLINE / musttail explosion in zstd_decompress_block.c on Windows COFF
            mod.addCMacro("ZSTD_NO_INLINE", "1");
            mod.addCMacro("DYNAMIC_BMI2", "0");
        }

        mod.addIncludePath(b.path("zstd/lib"));
        mod.addIncludePath(b.path("zstd/lib/common"));

        const c_flags: []const []const u8 = if (is_win_x64) &.{ "-O1", "-fno-vectorize", "-fno-slp-vectorize" } else &.{};

        for (c_files.items) |file_path| {
            mod.addCSourceFile(.{
                .file = b.path(file_path),
                .flags = c_flags,
            });
        }

        const lib = b.addLibrary(.{
            .name = "zstd",
            .linkage = .dynamic,
            .root_module = mod,
        });

        const install = b.addInstallArtifact(lib, .{
            .dest_dir = .{ .override = .{ .custom = spec.dir_name } },
        });
        b.getInstallStep().dependOn(&install.step);
    }
}
