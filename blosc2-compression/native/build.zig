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

    const zstd_root = "../../zstd-compression/native/zstd/lib";
    const lz4_root = "../../lz4-compression/native/lz4/lib";

    // 1. Collect C-Blosc2 core files (includes vendored BloscLZ)
    var c_files: std.ArrayList([]const u8) = .empty;
    collectCFiles(b, io, "c-blosc2/blosc", &c_files);

    // 2. Collect Zstd sources (including dictBuilder for ZDICT_* symbols used by Blosc2)
    collectCFiles(b, io, b.fmt("{s}/common", .{zstd_root}), &c_files);
    collectCFiles(b, io, b.fmt("{s}/compress", .{zstd_root}), &c_files);
    collectCFiles(b, io, b.fmt("{s}/decompress", .{zstd_root}), &c_files);
    collectCFiles(b, io, b.fmt("{s}/dictBuilder", .{zstd_root}), &c_files);

    // 3. Collect LZ4 core sources from sibling lz4-compression submodule
    c_files.append(b.allocator, b.fmt("{s}/lz4.c", .{lz4_root})) catch @panic("OOM");
    c_files.append(b.allocator, b.fmt("{s}/lz4hc.c", .{lz4_root})) catch @panic("OOM");

    // 4. Build shared library for each target OS/arch
    for (targets) |spec| {
        const resolved_target = b.resolveTargetQuery(spec.query);
        const is_win = (spec.query.os_tag == .windows);
        const is_win_x64 = (is_win and spec.query.cpu_arch == .x86_64);

        const mod = b.createModule(.{
            .target = resolved_target,
            .optimize = optimize,
            .link_libc = true,
        });

        mod.addCMacro("HAVE_ZSTD", "1");
        mod.addCMacro("ZSTD_DISABLE_ASM", "1");
        if (is_win) {
            mod.addCMacro("BLOSC_SHARED_LIBRARY", "1");
        }
        if (is_win_x64) {
            mod.addCMacro("ZSTD_NO_INLINE", "1");
            mod.addCMacro("DYNAMIC_BMI2", "0");
        }

        mod.addIncludePath(b.path("c-blosc2/include"));
        mod.addIncludePath(b.path("c-blosc2/blosc"));
        mod.addIncludePath(b.path(lz4_root));
        mod.addIncludePath(b.path(zstd_root));
        mod.addIncludePath(b.path(b.fmt("{s}/common", .{zstd_root})));
        mod.addIncludePath(b.path(b.fmt("{s}/dictBuilder", .{zstd_root})));

        const c_flags: []const []const u8 = if (is_win_x64) &.{ "-O1", "-fno-vectorize", "-fno-slp-vectorize" } else &.{};

        // Add C-Blosc2's Windows threading shim when targeting Windows
        if (is_win) {
            mod.addCSourceFile(.{
                .file = b.path("c-blosc2/blosc/win32/threading.c"),
                .flags = c_flags,
            });
        }

        for (c_files.items) |file_path| {
            // Skip architecture-specific SIMD shuffle/bitshuffle files for portable baseline build
            if (std.mem.indexOf(u8, file_path, "-ssse3.c") != null or
                std.mem.indexOf(u8, file_path, "-sse2.c") != null or
                std.mem.indexOf(u8, file_path, "-avx2.c") != null or
                std.mem.indexOf(u8, file_path, "-avx512.c") != null or
                std.mem.indexOf(u8, file_path, "-neon.c") != null or
                std.mem.indexOf(u8, file_path, "-altivec.c") != null) continue;

            mod.addCSourceFile(.{
                .file = b.path(file_path),
                .flags = c_flags,
            });
        }

        const lib = b.addLibrary(.{
            .name = "blosc2",
            .linkage = .dynamic,
            .root_module = mod,
        });

        const install = b.addInstallArtifact(lib, .{
            .dest_dir = .{ .override = .{ .custom = spec.dir_name } },
        });
        b.getInstallStep().dependOn(&install.step);
    }
}

fn collectCFiles(b: *std.Build, io: std.Io, dir_path: []const u8, list: *std.ArrayList([]const u8)) void {
    var dir = b.build_root.handle.openDir(io, dir_path, .{ .iterate = true }) catch @panic("Missing source dir");
    defer dir.close(io);

    var it = dir.iterate();
    while (it.next(io) catch @panic("Failed to iterate dir")) |entry| {
        if (entry.kind == .file and std.mem.endsWith(u8, entry.name, ".c")) {
            list.append(b.allocator, b.fmt("{s}/{s}", .{ dir_path, entry.name })) catch @panic("OOM");
        }
    }
}
