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

const stubs_header =
    \\#ifndef THIRD_PARTY_SNAPPY_OPENSOURCE_SNAPPY_STUBS_PUBLIC_H_
    \\#define THIRD_PARTY_SNAPPY_OPENSOURCE_SNAPPY_STUBS_PUBLIC_H_
    \\
    \\#include <cstddef>
    \\#include <cstdint>
    \\
    \\#if defined(__has_include) && __has_include(<sys/uio.h>)
    \\#include <sys/uio.h>
    \\#else
    \\struct iovec {
    \\  void* iov_base;
    \\  size_t iov_len;
    \\};
    \\#endif
    \\
    \\#define SNAPPY_MAJOR 1
    \\#define SNAPPY_MINOR 2
    \\#define SNAPPY_PATCHLEVEL 2
    \\#define SNAPPY_VERSION ((SNAPPY_MAJOR << 16) | (SNAPPY_MINOR << 8) | SNAPPY_PATCHLEVEL)
    \\
    \\namespace snappy {
    \\  using int8 = std::int8_t;
    \\  using uint8 = std::uint8_t;
    \\  using int16 = std::int16_t;
    \\  using uint16 = std::uint16_t;
    \\  using int32 = std::int32_t;
    \\  using uint32 = std::uint32_t;
    \\  using int64 = std::int64_t;
    \\  using uint64 = std::uint64_t;
    \\}  // namespace snappy
    \\
    \\#endif  // THIRD_PARTY_SNAPPY_OPENSOURCE_SNAPPY_STUBS_PUBLIC_H_
    \\
;

pub fn build(b: *std.Build) void {
    const optimize = b.option(std.builtin.OptimizeMode, "optimize", "Prioritize performance, safety, or binary size") orelse .ReleaseFast;

    const wf = b.addWriteFiles();
    _ = wf.add("snappy-stubs-public.h", stubs_header);
    const gen_inc_dir = wf.getDirectory();

    const cpp_sources = [_][]const u8{
        "snappy/snappy.cc",
        "snappy/snappy-c.cc",
        "snappy/snappy-sinksource.cc",
        "snappy/snappy-stubs-internal.cc",
    };

    for (targets) |spec| {
        const resolved_target = b.resolveTargetQuery(spec.query);

        const mod = b.createModule(.{
            .target = resolved_target,
            .optimize = optimize,
            .link_libc = true,
            .link_libcpp = true,
        });

        mod.addIncludePath(gen_inc_dir);
        mod.addIncludePath(b.path("snappy"));

        if (spec.query.os_tag == .windows) {
            mod.addCMacro("SNAPPY_EXPORT", "__declspec(dllexport)");
        }

        for (cpp_sources) |file_path| {
            mod.addCSourceFile(.{
                .file = b.path(file_path),
                .flags = &.{"-std=c++17"},
            });
        }

        const lib = b.addLibrary(.{
            .name = "snappy",
            .linkage = .dynamic,
            .root_module = mod,
        });

        const install = b.addInstallArtifact(lib, .{
            .dest_dir = .{ .override = .{ .custom = spec.dir_name } },
        });
        b.getInstallStep().dependOn(&install.step);
    }
}
