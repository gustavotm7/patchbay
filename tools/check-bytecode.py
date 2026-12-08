#!/usr/bin/env python3
"""Patchbay compiled-code policy check (privacy invariant 1; ADR 0019).

tools/check-policy.sh reads the Kotlin sources. This reads what actually ships: the class files in our own jars and in
every third-party jar, so a dependency, a generated class or a source pattern the greps miss can't open the network
unnoticed. It is a tripwire, not a proof: code can still reach the network through means no constant pool shows
(native code, reflection with computed names in a third-party jar).

  tools/check-bytecode.py PATH...          check jars, .aar files, distribution .zip/.tar files and class directories
  tools/check-bytecode.py --self-test      prove every rule fires on planted class files and the allowlists hold

How it decides:
  * Every class's constant pool lists the methods it calls and the classes it uses. A call to one of the SINKS below
    (opening a socket, resolving a name, starting a program, loading code, replacing TLS checks) is a "use".
  * Our own classes (dev/patchbay/...) may use a sink only inside the package that is allowed to: NetGuard's package
    for the network, the ffmpeg launcher for programs, the pinned-TLS package for trust managers (the same places
    check-policy.sh allows). Our classes may not contain internet URL strings at all.
  * A third-party class may use a sink only if tools/bytecode-allowlist.txt lists that sink for its jar, with a reason.
    A dependency update that starts using a new sink fails until someone reviews it and adds a line.

Pure standard library; no network; reads files only.
"""

from __future__ import annotations

import fnmatch
import io
import os
import random
import re
import struct
import sys
import tarfile
import tempfile
import zipfile
from dataclasses import dataclass, field

HERE = os.path.dirname(os.path.abspath(__file__))
ALLOWLIST = os.path.join(HERE, "bytecode-allowlist.txt")

# ---- what counts as a use ------------------------------------------------------------------------------------------------
# rule id -> list of "owner.member" patterns (fnmatch; the descriptor is matched as "owner.member:descriptor").
SINKS: dict[str, list[str]] = {
    # Opening a connection, listening, or sending a datagram.
    "NET": [
        "java/net/Socket.<init>:*", "java/net/Socket.connect:*",
        "java/net/ServerSocket.<init>:*", "java/net/ServerSocket.bind:*",
        "java/net/DatagramSocket.<init>:*", "java/net/DatagramSocket.connect:*", "java/net/DatagramSocket.send:*",
        "java/net/MulticastSocket.<init>:*", "java/net/MulticastSocket.joinGroup:*", "java/net/MulticastSocket.send:*",
        "java/nio/channels/SocketChannel.open:*", "java/nio/channels/SocketChannel.connect:*",
        "java/nio/channels/DatagramChannel.open:*", "java/nio/channels/DatagramChannel.connect:*", "java/nio/channels/DatagramChannel.send:*",
        "java/nio/channels/ServerSocketChannel.open:*", "java/nio/channels/AsynchronousSocketChannel.open:*",
        "java/nio/channels/AsynchronousSocketChannel.connect:*", "java/nio/channels/AsynchronousServerSocketChannel.open:*",
        "java/nio/channels/spi/SelectorProvider.open*Channel:*",
        "java/net/URL.openConnection:*", "java/net/URL.openStream:*", "java/net/URL.getContent:*", "java/net/URLConnection.connect:*",
        "java/net/http/HttpClient.*", "java/net/http/HttpClient$Builder.*",
        "javax/net/SocketFactory.createSocket:*", "javax/net/SocketFactory.getDefault:*",
        "javax/net/ssl/SSLSocketFactory.createSocket:*", "javax/net/ssl/SSLSocketFactory.getDefault:*",
        "javax/net/ServerSocketFactory.createServerSocket:*", "javax/net/ssl/SSLServerSocketFactory.createServerSocket:*",
        "android/net/Network.openConnection:*", "android/net/Network.bindSocket:*", "android/net/nsd/NsdManager.*",
        "android/webkit/WebView.load*", "android/app/DownloadManager.enqueue:*",
    ],
    # Name resolution reaches whatever DNS server the network hands out, which may be on the internet.
    "DNS": [
        "java/net/InetAddress.getByName:*", "java/net/InetAddress.getAllByName:*", "java/net/InetAddress.getLocalHost:*",
        "java/net/InetAddress.getHostName:*", "java/net/InetAddress.getCanonicalHostName:*",
        "java/net/InetSocketAddress.<init>:(Ljava/lang/String;I)V",
        "javax/naming/InitialContext.<init>:*", "javax/naming/directory/InitialDirContext.<init>:*",
    ],
    # Another program can do anything (curl, a script): only the reviewed ffmpeg launcher may start one.
    "PROC": [
        "java/lang/ProcessBuilder.<init>:*", "java/lang/ProcessBuilder.start:*", "java/lang/ProcessBuilder.startPipeline:*",
        "java/lang/Runtime.exec:*",
    ],
    # Loading code from bytes or from somewhere else.
    "LOAD": [
        "java/net/URLClassLoader.<init>:*", "java/net/URLClassLoader.newInstance:*", "java/lang/ClassLoader.defineClass:*",
        "java/lang/invoke/MethodHandles$Lookup.defineClass:*", "java/lang/invoke/MethodHandles$Lookup.defineHiddenClass:*",
        "dalvik/system/DexClassLoader.<init>:*", "dalvik/system/InMemoryDexClassLoader.<init>:*", "dalvik/system/PathClassLoader.<init>:*",
    ],
    # Looking a class up by name is how a socket could be opened without naming it.
    "REFLECT": ["java/lang/Class.forName:*", "java/lang/ClassLoader.loadClass:*"],
    # Handing a link to the browser or mail program sends the owner to the internet on Patchbay's behalf.
    "OPEN": [
        "java/awt/Desktop.browse:*", "java/awt/Desktop.mail:*", "androidx/compose/ui/platform/UriHandler.openUri:*",
        "androidx/compose/ui/text/LinkAnnotation$Url.<init>:*",  # a clickable link in text: Compose opens it through the UriHandler
        "android/content/Intent.<init>:(Ljava/lang/String;Landroid/net/Uri;)V", "android/net/Uri.parse:*",
    ],
    # Replacing TLS checks for everyone.
    "TLS": [
        "javax/net/ssl/HttpsURLConnection.setDefaultHostnameVerifier:*", "javax/net/ssl/HttpsURLConnection.setDefaultSSLSocketFactory:*",
        "javax/net/ssl/HttpsURLConnection.setHostnameVerifier:*", "javax/net/ssl/SSLContext.setDefault:*",
    ],
}
# Implementing one of these is a TLS decision of its own.
TLS_INTERFACES = {"javax/net/ssl/X509TrustManager", "javax/net/ssl/X509ExtendedTrustManager", "javax/net/ssl/TrustManager",
                  "javax/net/ssl/HostnameVerifier"}
TLS_SUPERS = {"javax/net/ssl/X509ExtendedTrustManager"}

OWN_PREFIX = "dev/patchbay/"
# Our own code: where each rule may be used (class-name prefixes), mirroring tools/check-policy.sh. The simulators ship in the desktop app for the
# demo home; they bind loopback only (their constructors refuse anything else) and may start a stand-in program in tests.
SIMULATORS = "dev/patchbay/simulators/"
OWN_ALLOWED: dict[str, tuple[str, ...]] = {
    "NET": ("dev/patchbay/core/net/", "dev/patchbay/android/GuardedPlayer", SIMULATORS),
    "DNS": ("dev/patchbay/core/net/", SIMULATORS),
    "PROC": ("dev/patchbay/core/media/", SIMULATORS),
    "LOAD": (),
    "REFLECT": (),
    "OPEN": (),
    "TLS": ("dev/patchbay/core/net/tls/",),
    "URL": (),
}
INTERNET_URL = re.compile(r"^(https?|wss?|ftp)://", re.I)


# ---- class-file reading --------------------------------------------------------------------------------------------------

class BadClass(Exception):
    pass


@dataclass
class ClassInfo:
    name: str
    super_name: str | None
    interfaces: list[str]
    members: set[str] = field(default_factory=set)  # "owner.name:descriptor"
    strings: set[str] = field(default_factory=set)


def parse_class(data: bytes) -> ClassInfo:
    """Reads the constant pool, this/super class and interfaces. Bounds-checked: a damaged file raises BadClass."""
    try:
        if len(data) < 10 or data[:4] != b"\xca\xfe\xba\xbe":
            raise BadClass("not a class file")
        count = struct.unpack_from(">H", data, 8)[0]
        pos = 10
        cp: list[tuple | None] = [None] * count
        i = 1
        while i < count:
            tag = data[pos]
            pos += 1
            if tag == 1:
                n = struct.unpack_from(">H", data, pos)[0]
                raw = data[pos + 2:pos + 2 + n]
                if len(raw) != n:
                    raise BadClass("truncated utf8")
                cp[i] = ("utf8", raw.decode("utf-8", "replace"))
                pos += 2 + n
            elif tag in (3, 4):
                pos += 4
            elif tag in (5, 6):
                pos += 8
                i += 1
            elif tag in (7, 8, 16, 19, 20):
                cp[i] = (tag, struct.unpack_from(">H", data, pos)[0])
                pos += 2
            elif tag in (9, 10, 11, 12, 17, 18):
                cp[i] = (tag,) + struct.unpack_from(">HH", data, pos)
                pos += 4
            elif tag == 15:
                pos += 3
            else:
                raise BadClass(f"unknown constant tag {tag}")
            i += 1
        access, this_i, super_i, n_if = struct.unpack_from(">HHHH", data, pos)
        pos += 8
        if_idx = struct.unpack_from(">" + "H" * n_if, data, pos) if n_if else ()
    except (struct.error, IndexError) as e:
        raise BadClass(str(e)) from None

    def utf(idx: int) -> str:
        e = cp[idx] if 0 < idx < count else None
        if not e or e[0] != "utf8":
            raise BadClass("bad utf8 index")
        return e[1]

    def cls(idx: int) -> str:
        e = cp[idx] if 0 < idx < count else None
        if not e or e[0] != 7:
            raise BadClass("bad class index")
        return utf(e[1])

    info = ClassInfo(cls(this_i), cls(super_i) if super_i else None, [cls(x) for x in if_idx])
    for e in cp:
        if not e:
            continue
        if e[0] in (9, 10, 11):
            nat = cp[e[2]] if 0 < e[2] < count else None
            if not nat or nat[0] != 12:
                raise BadClass("bad name-and-type")
            info.members.add(f"{cls(e[1])}.{utf(nat[1])}:{utf(nat[2])}")
        elif e[0] == 8:
            info.strings.add(utf(e[1]))
    return info


# ---- inputs --------------------------------------------------------------------------------------------------------------

HASH_SUFFIX = re.compile(r"-[0-9a-f]{24,}$")  # Compose desktop adds an MD5, written without leading zeros
VERSION_SPLIT = re.compile(r"^(?P<name>.+?)-(?P<ver>\d[0-9A-Za-z.+_-]*)$")


def artifact_name(file_name: str) -> str:
    """"kotlinx-coroutines-core-jvm-1.11.0.jar" -> "kotlinx-coroutines-core-jvm" (a hash suffix that packagers add is dropped too)."""
    base = os.path.basename(file_name)
    base = re.sub(r"\.(jar|aar)$", "", base)
    base = HASH_SUFFIX.sub("", base)
    m = VERSION_SPLIT.match(base)
    return m.group("name") if m else base


def classes_in_zip(z: zipfile.ZipFile, label: str):
    for n in z.namelist():
        if n.endswith(".class"):
            yield label, n, z.read(n)
        elif n.endswith((".jar", ".aar")) and not n.endswith("-sources.jar"):
            inner_label = artifact_name(n) if n.endswith(".jar") and not n.endswith("classes.jar") else label
            with zipfile.ZipFile(io.BytesIO(z.read(n))) as inner:
                yield from classes_in_zip(inner, inner_label)


def classes_in(path: str):
    """Yields (artifact, entry, bytes) for every class file under path."""
    if os.path.isdir(path):
        for root, _, files in os.walk(path):
            for f in sorted(files):
                p = os.path.join(root, f)
                if f.endswith(".class"):
                    with open(p, "rb") as fh:
                        yield "(classes)", os.path.relpath(p, path), fh.read()
                elif f.endswith((".jar", ".aar")):
                    yield from classes_in(p)
    elif path.endswith((".jar", ".aar")):
        with zipfile.ZipFile(path) as z:
            yield from classes_in_zip(z, artifact_name(path))
    elif path.endswith(".zip"):
        with zipfile.ZipFile(path) as z:
            for n in z.namelist():
                if n.endswith((".jar", ".aar")):
                    with zipfile.ZipFile(io.BytesIO(z.read(n))) as inner:
                        yield from classes_in_zip(inner, artifact_name(n))
    elif path.endswith((".tar", ".tar.gz", ".tgz")):
        with tarfile.open(path) as t:
            for m in t.getmembers():
                if m.isfile() and m.name.endswith((".jar", ".aar")):
                    fh = t.extractfile(m)
                    with zipfile.ZipFile(io.BytesIO(fh.read())) as inner:
                        yield from classes_in_zip(inner, artifact_name(m.name))
    else:
        raise SystemExit(f"check-bytecode: don't know how to read {path}")


# ---- allowlist -----------------------------------------------------------------------------------------------------------

def load_allowlist(path: str) -> list[tuple[str, str, str, int]]:
    """Lines: `<artifact glob> <RULE> <member glob>   # reason`. Every entry needs a reason."""
    out = []
    with open(path, encoding="utf-8") as fh:
        for no, line in enumerate(fh, 1):
            text = line.split("#", 1)[0].strip()
            if not text:
                continue
            parts = text.split()
            if len(parts) != 3 or parts[1] not in SINKS:
                raise SystemExit(f"{path}:{no}: expected `<artifact glob> <RULE> <member glob>  # reason`")
            if "#" not in line or not line.split("#", 1)[1].strip():
                raise SystemExit(f"{path}:{no}: every allowlist entry needs a reason after #")
            out.append((parts[0], parts[1], parts[2], no))
    return out


# ---- the check -----------------------------------------------------------------------------------------------------------

def uses(info: ClassInfo) -> list[tuple[str, str]]:
    found = []
    for member in sorted(info.members):
        for rule, patterns in SINKS.items():
            if any(fnmatch.fnmatchcase(member, p) for p in patterns):
                found.append((rule, member))
    for iface in info.interfaces:
        if iface in TLS_INTERFACES:
            found.append(("TLS", f"implements {iface}"))
    if info.super_name in TLS_SUPERS:
        found.append(("TLS", f"extends {info.super_name}"))
    return found


def check(paths: list[str], allowlist: list[tuple[str, str, str, int]]) -> tuple[list[str], dict, int]:
    violations: list[str] = []
    used_entries: set[int] = set()
    scanned = 0
    seen: set[tuple[str, str]] = set()
    for artifact, entry, data in (c for p in paths for c in classes_in(p)):
        try:
            info = parse_class(data)
        except BadClass as e:
            violations.append(f"[PARSE] {artifact}:{entry}: unreadable class file ({e})")
            continue
        if (artifact, info.name) in seen:
            continue
        seen.add((artifact, info.name))
        scanned += 1
        own = info.name.startswith(OWN_PREFIX)
        for rule, member in uses(info):
            if own:
                if not any(info.name.startswith(p) for p in OWN_ALLOWED[rule]):
                    violations.append(f"[{rule}] {info.name} ({artifact}) uses {member}")
                continue
            hit = [no for (a, r, m, no) in allowlist if r == rule and fnmatch.fnmatchcase(artifact, a) and fnmatch.fnmatchcase(member, m)]
            if hit:
                used_entries.update(hit)
            else:
                violations.append(f"[{rule}] {artifact}: {info.name} uses {member} (not in tools/bytecode-allowlist.txt)")
        if own:
            for s in sorted(info.strings):
                if INTERNET_URL.match(s.strip()):
                    violations.append(f"[URL] {info.name} ({artifact}) holds an internet URL: {s[:80]}")
    unused = {no: (a, r, m) for (a, r, m, no) in allowlist if no not in used_entries}
    return violations, unused, scanned


def main(argv: list[str]) -> int:
    if argv[:1] == ["--self-test"]:
        return self_test()
    if not argv:
        print(__doc__)
        return 2
    allow = load_allowlist(ALLOWLIST)
    violations, unused, scanned = check(argv, allow)
    for v in violations:
        print(f"BYTECODE POLICY VIOLATION {v}", file=sys.stderr)
    if scanned == 0:
        print("check-bytecode: no class files found in the given paths", file=sys.stderr)
        return 1
    if unused:
        print(f"check-bytecode: {len(unused)} allowlist entries were not needed by these inputs (fine if another build ships them):")
        for no, (a, r, m) in sorted(unused.items()):
            print(f"  line {no}: {a} {r} {m}")
    if violations:
        print(f"check-bytecode: {len(violations)} violation(s) in {scanned} classes. See CLAUDE.md invariant 1 and ADR 0019.", file=sys.stderr)
        return 1
    print(f"check-bytecode: OK ({scanned} classes)")
    return 0


# ---- self-test: planted class files --------------------------------------------------------------------------------------

def make_class(name: str, refs: list[tuple[str, str, str]] = (), strings: list[str] = (), interfaces: list[str] = (),
               super_name: str = "java/lang/Object") -> bytes:
    """A minimal class file whose constant pool holds the given method references and strings (enough for this checker)."""
    pool: list[bytes] = []
    index: dict[tuple, int] = {}

    def add(key: tuple, raw: bytes) -> int:
        if key not in index:
            pool.append(raw)
            index[key] = len(pool)
        return index[key]

    def utf(s: str) -> int:
        b = s.encode()
        return add(("u", s), b"\x01" + struct.pack(">H", len(b)) + b)

    def klass(s: str) -> int:
        return add(("c", s), b"\x07" + struct.pack(">H", utf(s)))

    this_i = klass(name)
    super_i = klass(super_name)
    ifs = [klass(i) for i in interfaces]
    for owner, member, desc in refs:
        o = klass(owner)
        nat = add(("nt", member, desc), b"\x0c" + struct.pack(">HH", utf(member), utf(desc)))
        add(("m", owner, member, desc), b"\x0a" + struct.pack(">HH", o, nat))
    for s in strings:
        add(("s", s), b"\x08" + struct.pack(">H", utf(s)))
    body = b"".join(pool)
    head = b"\xca\xfe\xba\xbe" + struct.pack(">HHH", 0, 61, len(pool) + 1)
    tail = struct.pack(">HHHH", 0x21, this_i, super_i, len(ifs)) + b"".join(struct.pack(">H", i) for i in ifs) + struct.pack(">HHH", 0, 0, 0)
    return head + body + tail


def self_test() -> int:
    sock = ("java/net/Socket", "<init>", "(Ljava/lang/String;I)V")
    url = ("java/net/URL", "openConnection", "()Ljava/net/URLConnection;")
    with tempfile.TemporaryDirectory() as tmp:
        own = os.path.join(tmp, "core-jvm-1.0.jar")
        with zipfile.ZipFile(own, "w") as z:
            z.writestr("dev/patchbay/core/adapter/Bad.class", make_class("dev/patchbay/core/adapter/Bad", [sock]))
            z.writestr("dev/patchbay/core/adapter/Dns.class", make_class("dev/patchbay/core/adapter/Dns", [("java/net/InetAddress", "getByName", "(Ljava/lang/String;)Ljava/net/InetAddress;")]))
            z.writestr("dev/patchbay/core/adapter/Run.class", make_class("dev/patchbay/core/adapter/Run", [("java/lang/ProcessBuilder", "<init>", "([Ljava/lang/String;)V")]))
            z.writestr("dev/patchbay/core/adapter/Look.class", make_class("dev/patchbay/core/adapter/Look", [("java/lang/Class", "forName", "(Ljava/lang/String;)Ljava/lang/Class;")]))
            z.writestr("dev/patchbay/core/adapter/Load.class", make_class("dev/patchbay/core/adapter/Load", [("java/net/URLClassLoader", "<init>", "([Ljava/net/URL;)V")]))
            z.writestr("dev/patchbay/core/adapter/Trust.class", make_class("dev/patchbay/core/adapter/Trust", interfaces=["javax/net/ssl/X509TrustManager"]))
            z.writestr("dev/patchbay/core/adapter/Phone.class", make_class("dev/patchbay/core/adapter/Phone", strings=["https://telemetry.example.com/collect"]))
            z.writestr("dev/patchbay/ui/Help.class", make_class("dev/patchbay/ui/Help", [("androidx/compose/ui/platform/UriHandler", "openUri", "(Ljava/lang/String;)V")]))
            # Allowed places: NetGuard's package may open sockets; the launcher may start ffmpeg; pinned TLS may implement a trust manager.
            z.writestr("dev/patchbay/core/net/NetGuard.class", make_class("dev/patchbay/core/net/NetGuard", [sock]))
            z.writestr("dev/patchbay/core/media/VideoDecoder.class", make_class("dev/patchbay/core/media/VideoDecoder", [("java/lang/ProcessBuilder", "start", "()Ljava/lang/Process;")]))
            z.writestr("dev/patchbay/core/net/tls/PinnedTls$Pin.class", make_class("dev/patchbay/core/net/tls/PinnedTls$Pin", interfaces=["javax/net/ssl/X509TrustManager"]))
            z.writestr("dev/patchbay/core/Plain.class", make_class("dev/patchbay/core/Plain", strings=["patchbay://not-the-internet"]))
        lib = os.path.join(tmp, "dist.zip")
        with zipfile.ZipFile(lib, "w") as z:
            for jar, cls_name, refs in [("lib/known-lib-2.0.jar", "org/known/Http", [url]),
                                        ("lib/sneaky-lib-1.0.jar", "org/sneaky/Beacon", [url]),
                                        ("lib/plain-lib-3.1-0123456789abcdef0123456789abcdef.jar", "org/plain/Util", [])]:
                buf = io.BytesIO()
                with zipfile.ZipFile(buf, "w") as j:
                    j.writestr(cls_name + ".class", make_class(cls_name, refs))
                z.writestr(jar, buf.getvalue())
        damaged = os.path.join(tmp, "damaged")
        os.makedirs(damaged)
        with open(os.path.join(damaged, "X.class"), "wb") as fh:
            fh.write(make_class("org/x/X", [sock])[:25])
        allow = [("known-lib", "NET", "java/net/URL.openConnection:*", 1)]
        violations, unused, scanned = check([own, lib, damaged], allow)

    text = "\n".join(violations)
    expect = {
        "NET own": "[NET] dev/patchbay/core/adapter/Bad ",
        "DNS own": "[DNS] dev/patchbay/core/adapter/Dns ",
        "PROC own": "[PROC] dev/patchbay/core/adapter/Run ",
        "REFLECT own": "[REFLECT] dev/patchbay/core/adapter/Look ",
        "LOAD own": "[LOAD] dev/patchbay/core/adapter/Load ",
        "TLS own": "[TLS] dev/patchbay/core/adapter/Trust ",
        "URL own": "[URL] dev/patchbay/core/adapter/Phone ",
        "OPEN own": "[OPEN] dev/patchbay/ui/Help ",
        "third party not allowlisted": "[NET] sneaky-lib: org/sneaky/Beacon",
        "damaged class": "[PARSE]",
    }
    forbidden = {
        "NetGuard flagged": "dev/patchbay/core/net/NetGuard",
        "launcher flagged": "dev/patchbay/core/media/VideoDecoder",
        "pinned TLS flagged": "PinnedTls",
        "allowlisted library flagged": "known-lib",
        "non-internet scheme flagged": "dev/patchbay/core/Plain",
    }
    ok = True
    for what, needle in expect.items():
        if needle not in text:
            print(f"self-test: {what} was not caught", file=sys.stderr)
            ok = False
    for what, needle in forbidden.items():
        if needle in text:
            print(f"self-test: {what}", file=sys.stderr)
            ok = False
    if unused:
        print("self-test: a used allowlist entry was reported unused", file=sys.stderr)
        ok = False
    if artifact_name("skiko-awt-runtime-windows-x64-0.9.4-0123456789abcdef0123456789abcdef.jar") != "skiko-awt-runtime-windows-x64" \
            or artifact_name("kotlinx-coroutines-core-jvm-1.11.0.jar") != "kotlinx-coroutines-core-jvm" or artifact_name("core-jvm-0.1.0-dev.jar") != "core-jvm":
        print("self-test: jar names are not reduced to artifact names", file=sys.stderr)
        ok = False
    # Damaged input of every length never crashes the reader.
    sample = make_class("dev/patchbay/X", [sock, url], ["https://x"], ["javax/net/ssl/HostnameVerifier"])
    rnd = random.Random(0x50424331)
    for _ in range(20_000):
        b = bytearray(sample)
        for _ in range(1 + rnd.randrange(4)):
            b[rnd.randrange(len(b))] = rnd.randrange(256)
        if rnd.randrange(4) == 0:
            b = b[:rnd.randrange(len(b) + 1)]
        try:
            parse_class(bytes(b))
        except BadClass:
            pass
    if ok:
        print(f"bytecode self-test: all {len(expect)} planted uses caught; allowlists hold; {scanned} planted classes read")
        return 0
    return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
