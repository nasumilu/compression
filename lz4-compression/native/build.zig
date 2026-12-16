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

    const c_sources = [_][]const u8{
        "lz4/lib/lz4.c",
        "lz4/lib/lz4hc.c",
        "lz4/lib/lz4frame.c",
        "lz4/lib/xxhash.c",
    };

    for (targets) |spec| {
        const resolved_target = b.resolveTargetQuery(spec.query);

        const mod = b.createModule(.{
            .target = resolved_target,
            .optimize = optimize,
            .link_libc = true,
        });

        if (spec.query.os_tag == .windows) {
            mod.addCMacro("LZ4_DLL_EXPORT", "1");
        }

        mod.addIncludePath(b.path("lz4/lib"));

        for (c_sources) |file_path| {
            mod.addCSourceFile(.{
                .file = b.path(file_path),
                .flags = &.{},
            });
        }

        const lib = b.addLibrary(.{
            .name = "lz4",
            .linkage = .dynamic,
            .root_module = mod,
        });

        const install = b.addInstallArtifact(lib, .{
            .dest_dir = .{ .override = .{ .custom = spec.dir_name } },
        });
        b.getInstallStep().dependOn(&install.step);
    }
}
