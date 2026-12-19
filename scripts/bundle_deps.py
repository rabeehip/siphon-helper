#!/usr/bin/env python3
"""Collect transitive Termux shared-library dependencies for Android binaries.

Runs inside the termux-package-builder Docker container so every DT_NEEDED
library installed in /data/data/com.termux/files/usr/lib is bundled alongside
the extracted package's usr/lib directory (preventing missing-SONAME crashes
on Android when using -I prebuilt Termux dependencies).
"""

import os
import re
import shutil
import subprocess
import sys
from collections import deque
from pathlib import Path

TERMUX_LIB = Path("/data/data/com.termux/files/usr/lib")
NEEDED_RE = re.compile(r"\(NEEDED\)\s+Shared library:\s+\[([^\]]+)\]")

# Android system libraries provided by /system/lib{,64} on-device
ANDROID_SYSTEM_LIBS = {
    "libc.so",
    "libm.so",
    "libdl.so",
    "liblog.so",
    "libz.so",
    "libandroid.so",
    "libEGL.so",
    "libGLESv1_CM.so",
    "libGLESv2.so",
    "libGLESv3.so",
    "libOpenSLES.so",
    "libOpenMAXAL.so",
    "libmediandk.so",
    "libcamera2ndk.so",
    "libjnigraphics.so",
    "libneuralnetworks.so",
    "libvulkan.so",
    "libnativewindow.so",
    "libsync.so",
    "libaaudio.so",
    "libamidi.so",
    "libbinder_ndk.so",
}


def get_needed(elf_path: Path) -> list[str]:
    for tool in ("readelf", "llvm-readelf"):
        if shutil.which(tool):
            res = subprocess.run(
                [tool, "-d", str(elf_path)],
                capture_output=True,
                text=True,
            )
            if res.returncode == 0:
                return NEEDED_RE.findall(res.stdout)
    return []


def copy_with_symlink(src: Path, dst_dir: Path) -> Path | None:
    dst = dst_dir / src.name
    if src.is_symlink():
        target = os.readlink(src)
        if not dst.exists() and not dst.is_symlink():
            os.symlink(target, dst)
        resolved = (src.parent / target).resolve()
        if resolved.exists() and resolved.parent == TERMUX_LIB:
            real_dst = dst_dir / resolved.name
            if not real_dst.exists():
                shutil.copy2(resolved, real_dst)
            return resolved
        return None
    if not dst.exists():
        shutil.copy2(src, dst)
    return src


def main() -> None:
    if len(sys.argv) < 3:
        print("Usage: bundle_deps.py <dst_usr_lib_dir> <seed_path> [<seed_path> ...]", file=sys.stderr)
        sys.exit(1)

    dst_lib = Path(sys.argv[1])
    dst_lib.mkdir(parents=True, exist_ok=True)

    queue: deque[Path] = deque()
    seen_files: set[str] = set()

    for arg in sys.argv[2:]:
        p = Path(arg)
        if p.is_dir():
            for f in p.rglob("*.so*"):
                if f.is_file() and not f.is_symlink():
                    queue.append(f)
        elif p.is_file():
            queue.append(p)

    copied = 0
    while queue:
        cur = queue.popleft()
        key = str(cur.resolve())
        if key in seen_files:
            continue
        seen_files.add(key)

        for lib_name in get_needed(cur):
            if lib_name in ANDROID_SYSTEM_LIBS:
                continue
            cand = TERMUX_LIB / lib_name
            if not cand.exists() and not cand.is_symlink():
                continue
            real_file = copy_with_symlink(cand, dst_lib)
            copied += 1
            if real_file is not None:
                queue.append(real_file)

    # Bundle OpenSSL dynamically-loaded provider modules (e.g. legacy.so) whenever libcrypto is used
    has_libcrypto = any(p.name.startswith("libcrypto.so") for p in dst_lib.iterdir())
    ossl_src = TERMUX_LIB / "ossl-modules"
    if has_libcrypto and ossl_src.is_dir():
        ossl_dst = dst_lib / "ossl-modules"
        ossl_dst.mkdir(parents=True, exist_ok=True)
        for mod in ossl_src.iterdir():
            if mod.is_file() or mod.is_symlink():
                real_mod = copy_with_symlink(mod, ossl_dst)
                copied += 1
                if real_mod is not None:
                    for lib_name in get_needed(real_mod):
                        if lib_name in ANDROID_SYSTEM_LIBS:
                            continue
                        cand = TERMUX_LIB / lib_name
                        if cand.exists() or cand.is_symlink():
                            copy_with_symlink(cand, dst_lib)

    print(f"Bundled {copied} transitive Termux shared library entries into {dst_lib}")


if __name__ == "__main__":
    main()
