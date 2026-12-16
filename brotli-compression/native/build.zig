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
    collectCFiles(b, io, "brotli/c/common", &c_files);
    collectCFiles(b, io, "brotli/c/enc", &c_files);
    collectCFiles(b, io, "brotli/c/dec", &c_files);

    for (targets) |spec| {
        const resolved_target = b.resolveTargetQuery(spec.query);

        const mod = b.createModule(.{
            .target = resolved_target,
            .optimize = optimize,
            .link_libc = true,
        });

        mod.addIncludePath(b.path("brotli/c/include"));

        if (spec.query.os_tag == .windows) {
            mod.addCMacro("BROTLI_SHARED_COMPILATION", "1");
            mod.addCMacro("BROTLICOMMON_SHARED_COMPILATION", "1");
            mod.addCMacro("BROTLIENC_SHARED_COMPILATION", "1");
            mod.addCMacro("BROTLIDEC_SHARED_COMPILATION", "1");
        }

        for (c_files.items) |file_path| {
            mod.addCSourceFile(.{
                .file = b.path(file_path),
                .flags = &.{},
            });
        }

        const lib = b.addLibrary(.{
            .name = "brotli",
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
