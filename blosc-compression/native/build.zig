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

    // 1. Collect C-Blosc core files
    var c_files: std.ArrayList([]const u8) = .empty;
    collectCFiles(b, io, "c-blosc/blosc", &c_files);

    // 2. Discover bundled codec subdirectories under c-blosc/internal-complibs (lz4, zstd, zlib)
    var lz4_dir: ?[]const u8 = null;
    var zlib_dir: ?[]const u8 = null;
    var zstd_dir: ?[]const u8 = null;

    var comp_dir = b.build_root.handle.openDir(io, "c-blosc/internal-complibs", .{ .iterate = true }) catch @panic("Missing internal-complibs");
    defer comp_dir.close(io);

    var it = comp_dir.iterate();
    while (it.next(io) catch @panic("Failed to iterate internal-complibs")) |entry| {
        if (entry.kind != .directory) continue;
        const full_path = b.fmt("c-blosc/internal-complibs/{s}", .{entry.name});
        if (std.mem.startsWith(u8, entry.name, "lz4-")) {
            lz4_dir = full_path;
            collectCFiles(b, io, full_path, &c_files);
        } else if (std.mem.startsWith(u8, entry.name, "zlib-")) {
            zlib_dir = full_path;
            collectCFiles(b, io, full_path, &c_files);
        } else if (std.mem.startsWith(u8, entry.name, "zstd-")) {
            zstd_dir = full_path;
            collectCFiles(b, io, b.fmt("{s}/common", .{full_path}), &c_files);
            collectCFiles(b, io, b.fmt("{s}/compress", .{full_path}), &c_files);
            collectCFiles(b, io, b.fmt("{s}/decompress", .{full_path}), &c_files);
        }
    }

    // 3. Build shared library for each target OS/arch
    for (targets) |spec| {
        const resolved_target = b.resolveTargetQuery(spec.query);
        const is_win_x64 = (spec.query.os_tag == .windows and spec.query.cpu_arch == .x86_64);

        const mod = b.createModule(.{
            .target = resolved_target,
            .optimize = optimize,
            .link_libc = true,
        });

        // Enable bundled codecs & export symbols on Windows
        mod.addCMacro("HAVE_LZ4", "1");
        mod.addCMacro("HAVE_ZLIB", "1");
        mod.addCMacro("HAVE_ZSTD", "1");
        mod.addCMacro("ZSTD_DISABLE_ASM", "1");
        if (spec.query.os_tag == .windows) {
            mod.addCMacro("BLOSC_SHARED_LIBRARY", "1");
        }
        if (is_win_x64) {
            mod.addCMacro("ZSTD_NO_INLINE", "1");
            mod.addCMacro("DYNAMIC_BMI2", "0");
        }

        mod.addIncludePath(b.path("c-blosc/blosc"));
        if (lz4_dir) |d| mod.addIncludePath(b.path(d));
        if (zlib_dir) |d| mod.addIncludePath(b.path(d));
        if (zstd_dir) |d| {
            mod.addIncludePath(b.path(d));
            mod.addIncludePath(b.path(b.fmt("{s}/common", .{d})));
        }

        const c_flags: []const []const u8 = if (is_win_x64) &.{ "-O1", "-fno-vectorize", "-fno-slp-vectorize" } else &.{};

        for (c_files.items) |file_path| {
            // Skip C-Blosc's internal test/benchmark helper if present
            if (std.mem.endsWith(u8, file_path, "win32/pthread.c") and spec.query.os_tag != .windows) continue;
            mod.addCSourceFile(.{
                .file = b.path(file_path),
                .flags = c_flags,
            });
        }

        const lib = b.addLibrary(.{
            .name = "blosc",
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
