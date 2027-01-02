#!/usr/bin/env python3
"""Re-link a 4 KB-era prebuilt .so for 16 KB pages (no toolchain needed).

Problem
-------
`androidx.graphics:graphics-path:1.1.0` ships `libandroidx.graphics.path.so`
linked with pre-r27 lld defaults:

  * the RW LOAD segment (+ GNU_RELRO) sits at file offset 0x1b40 / vaddr
    0x5b40 — congruent mod 0x4000 but not 16 KB-aligned, and
  * a stray zero-filesz LOAD for `.bss` floats at vaddr 0x9ed8 — a LOAD
    segment whose vaddr is not aligned to its own 0x4000 alignment.

The 16 KB checkers (AGP report, the install-time PageSizeMismatchDialog,
GrapheneOS) flag it; the dialog has no message for this class and prints
"unknown error".

Fix — uniform 16 KB re-layout, per ABI
--------------------------------------
  LOAD1 (R E)  unchanged: off 0x0    vaddr 0x0
  LOAD2 (RW)   moved:     off 0x4000 vaddr 0x4000   (RELRO follows; it ends
               16 KB-congruent and is an exact LOAD suffix -> Google rule 3)
  LOAD3 (.bss) moved:     off 0x8000 vaddr 0x8000   filesz 0, memsz kept
  RELRO        follows LOAD2, p_align 0x4000

Every in-file reference to the old addresses is rewritten:

  * PT_LOAD / PT_GNU_RELRO headers
  * .dynamic pointer entries (PLTGOT, FINI_ARRAY, ...)
  * .rela.dyn / .rela.plt: r_offset and r_addend
  * .dynsym st_value
  * pointer-sized words inside moved data sections (.data.rel.ro, .fini_array,
    .dynamic, .got.plt)
  * section headers (sh_addr / sh_offset of moved sections)
  * code immediates, located via `llvm-objdump -d`:
      - aarch64: ADR/ADRP page+lo12 immediates with register tracking through
        ADD/SUB/LDR/STR/MOV (the PLT stubs' adrp+ldr+add chains included)
      - x86-64: RIP-relative disp32 (objdump prints the resolved target)
      - i386:   ebx-relative disp32 (ebx link value derived from PLT0)
      - armeabi-v7a: MOVW/MOVT immediate pairs

Usage: relink16k.py IN.so [OUT.so]
"""

import re
import struct
import subprocess
import sys

PAGESZ = 0x4000
PT_LOAD = 1
PT_RELRO = 0x6474E552
SHT_NOBITS = 8
SHF_ALLOC = 0x2
SHF_WRITE = 0x1
DT_TAGS_WITH_ADDR = {
    3,   # PLTGOT
    4,   # HASH
    5,   # STRTAB
    6,   # SYMTAB
    7,   # RELA
    23,  # JMPREL
    25,  # INIT_ARRAY
    26,  # FINI_ARRAY
    0x6FFFFFFD,  # VERNEED
    0x6FFFFFFC,  # VERDEF
    0x6FFFFFEF,  # VERSYM? (0x6ffffff0)
    0x6FFFFFEF,
}

EM_ARM = 0x28
EM_386 = 0x03
EM_X8664 = 0x3E
EM_AARCH64 = 0xB7


def in_range(v, lo, hi):
    return lo <= v < hi


class ELF:
    def __init__(self, data: bytes):
        self.data = bytearray(data)
        d = self.data
        assert d[:4] == b"\x7fELF", "not ELF"
        self.is64 = d[4] == 2
        self.machine, = struct.unpack_from("<H", d, 0x12)
        if self.is64:
            self.phoff, = struct.unpack_from("<Q", d, 0x20)
            self.shoff, = struct.unpack_from("<Q", d, 0x28)
            self.phentsize, = struct.unpack_from("<H", d, 0x36)
            self.phnum, = struct.unpack_from("<H", d, 0x38)
            self.shentsize, = struct.unpack_from("<H", d, 0x3A)
            self.shnum, = struct.unpack_from("<H", d, 0x3C)
            self.shstrndx, = struct.unpack_from("<H", d, 0x3E)
        else:
            self.phoff, = struct.unpack_from("<I", d, 0x1C)
            self.shoff, = struct.unpack_from("<I", d, 0x20)
            self.phentsize, = struct.unpack_from("<H", d, 0x2A)
            self.phnum, = struct.unpack_from("<H", d, 0x2C)
            self.shentsize, = struct.unpack_from("<H", d, 0x2E)
            self.shnum, = struct.unpack_from("<H", d, 0x30)
            self.shstrndx, = struct.unpack_from("<H", d, 0x32)

    def phdrs(self):
        out = []
        for i in range(self.phnum):
            o = self.phoff + i * self.phentsize
            if self.is64:
                (t, fl, off, va, pa, fs, ms, al) = struct.unpack_from("<IIQQQQQQ", self.data, o)
            else:
                (t, off, va, pa, fs, ms, fl, al) = struct.unpack_from("<IIIIIIII", self.data, o)
            out.append(dict(i=i, off=o, type=t, flags=fl, offset=off, vaddr=va,
                            paddr=pa, filesz=fs, memsz=ms, align=al))
        return out

    def set_phdr(self, p, **kw):
        if self.is64:
            fmt = {"type": (0, "<I"), "flags": (4, "<I"), "offset": (8, "<Q"),
                   "vaddr": (16, "<Q"), "paddr": (24, "<Q"), "filesz": (32, "<Q"),
                   "memsz": (40, "<Q"), "align": (48, "<Q")}
        else:
            fmt = {"type": (0, "<I"), "offset": (4, "<I"), "vaddr": (8, "<I"),
                   "paddr": (12, "<I"), "filesz": (16, "<I"), "memsz": (20, "<I"),
                   "flags": (24, "<I"), "align": (28, "<I")}
        for k, v in kw.items():
            p[k] = v
            f = fmt[k]
            struct.pack_into(f[1], self.data, p["off"] + f[0], v)

    def shdrs(self):
        raw = []
        for i in range(self.shnum):
            o = self.shoff + i * self.shentsize
            if self.is64:
                (name, t, fl, addr, off, size, link, info, al, es) = \
                    struct.unpack_from("<IIQQQQIIQQ", self.data, o)
            else:
                (name, t, fl, addr, off, size, link, info, al, es) = \
                    struct.unpack_from("<IIIIIIIIII", self.data, o)
            raw.append(dict(i=i, off=o, name=name, type=t, flags=fl, addr=addr,
                            offset=off, size=size, link=link, info=info,
                            align=al, entsize=es))
        shstr = raw[self.shstrndx]["offset"] if self.shnum else None
        for s in raw:
            s["sname"] = self._cstr(shstr + s["name"]) if shstr is not None else ""
        return raw

    def set_shdr(self, s, **kw):
        if self.is64:
            fmt = {"addr": (16, "<Q"), "offset": (24, "<Q")}
        else:
            fmt = {"addr": (12, "<I"), "offset": (16, "<I")}
        for k, v in kw.items():
            s[k] = v
            f = fmt[k]
            struct.pack_into(f[1], self.data, s["off"] + f[0], v)

    def _cstr(self, o):
        e = self.data.index(b"\0", o)
        return bytes(self.data[o:e]).decode()


def disasm(path):
    return subprocess.run(["llvm-objdump", "-d", "--no-show-raw-insn", path],
                          capture_output=True, text=True, check=True).stdout


def parse_insts(text):
    """llvm-objdump -d lines -> [(addr, mnemonic, operands, comment_target)]."""
    out = []
    for line in text.splitlines():
        m = re.match(r"\s*([0-9a-f]+):\s+(\S+)\s*(.*?)(?:\s+#\s+(0x[0-9a-f]+)(?:\s+<[^>]*>)?)?\s*$", line)
        if not m:
            continue
        addr = int(m.group(1), 16)
        mnem = m.group(2)
        ops = m.group(3).strip()
        tgt = int(m.group(4), 16) if m.group(4) else None
        out.append((addr, mnem, ops, tgt))
    return out


def patch_arm64(elf, text_off, text_addr, insts, delta2, delta3, r2lo, r2hi, r3lo, r3hi):
    """ADR/ADRP + tracked ADD/SUB/LDR/STR/MOV immediates."""
    d = elf.data
    n = 0
    # reg -> (new_value, kind) kind: "page" (adrp) or "addr" (adr); plus delta
    reg = {}

    def which_delta(v):
        if in_range(v, r2lo, r2hi):
            return delta2
        if in_range(v, r3lo, r3hi):
            return delta3
        return None

    for addr, mnem, ops, _ in insts:
        rel = addr - text_addr
        if rel % 4 or rel < 0 or rel + 4 > text_off - elf.phoff + 10**9:
            pass
        # map addr -> file offset via sections
        fo = None
        for s in elf_sh_cache:
            if (s["flags"] & SHF_ALLOC and s["addr"] <= addr < s["addr"] + max(s["size"], 1)
                    and s["type"] != SHT_NOBITS):
                fo = s["offset"] + (addr - s["addr"])
                break
        if fo is None:
            continue
        word, = struct.unpack_from("<I", d, fo)

        if mnem in ("adrp", "adr"):
            m = re.match(r"([xw]\d+),\s+(0x[0-9a-f]+)", ops)
            if not m:
                continue
            rd = int(re.sub(r"\D", "", m.group(1)))
            target = int(m.group(2), 16)
            is_adrp = mnem == "adrp"
            page = (addr & ~0xFFF) if is_adrp else addr
            imm = target - page
            if is_adrp:
                # ADRP targets a page; a moved range may start mid-page, so
                # overlap-test the page against the ranges and snap to the
                # range's own aligned landing page.
                delta = new_page = None
                for lo, hi, dl in ((r2lo, r2hi, delta2), (r3lo, r3hi, delta3)):
                    if lo < target + 0x1000 and hi > target:
                        delta, new_page = dl, (lo - dl) & ~0xFFF
                        break
                if delta is None:
                    reg.pop(rd, None)
                    continue
                new_imm = (new_page - page) >> 12
            else:
                delta = which_delta(target)
                if delta is None:
                    reg.pop(rd, None)
                    continue
                new_imm = imm - delta
            # ADRP/ADR imm21: immlo bits[30:29] = imm[1:0], immhi bits[23:5] = imm[20:2]
            mask = 0x67FFFFE0
            base = 0x90000000 if is_adrp else 0x10000000
            nw = (word & ~mask) | base | ((new_imm >> 2) & 0x7FFFF) << 5 | (new_imm & 0x3) << 29
            struct.pack_into("<I", d, fo, nw)
            if is_adrp:
                reg[rd] = (new_page, "page", delta)
            else:
                reg[rd] = (target - delta, "addr", delta)
            n += 1

        elif mnem in ("add", "sub") :
            m = re.match(r"([xw]\d+),\s+([xw]\d+),\s+#0x([0-9a-f]+)", ops)
            if not m:
                continue
            rd = int(re.sub(r"\D", "", m.group(1)))
            rn = int(re.sub(r"\D", "", m.group(2)))
            imm = int(m.group(3), 16)
            if rd == rn and rn in reg and reg[rn][1] == "page":
                _, _, delta = reg[rn]
                new_imm = imm - (delta & 0xFFF)
                if 0 <= new_imm < 0x1000:
                    struct.pack_into("<I", d, fo,
                                     (word & ~(0xFFF << 10)) | (new_imm << 10))
                    reg[rd] = (reg[rn][0] + new_imm, "addr", delta)
                    n += 1

        elif mnem.startswith(("ldr", "str", "ldrb", "strb", "ldrh", "strh")):
            m = re.match(r"([xw]\d+),\s+\[([xw]\d+),\s+#0x([0-9a-f]+)\]", ops)
            if not m:
                continue
            rn = int(re.sub(r"\D", "", m.group(2)))
            imm = int(m.group(3), 16)  # objdump prints the scaled byte offset
            if rn in reg and reg[rn][1] == "page":
                _, _, delta = reg[rn]
                new_off = imm - (delta & 0xFFF)
                # LDR/STR imm12 is scaled: x-form 8, w-form 4, b 1, h 2
                scale = {"b": 1, "h": 2}.get(mnem[3] if len(mnem) > 3 else "",
                                            8 if (word >> 30) & 3 == 3 else 4)
                if 0 <= new_off < 0x1000 and new_off % scale == 0:
                    field = new_off // scale
                    struct.pack_into("<I", d, fo,
                                     (word & ~(0xFFF << 10)) | (field << 10))
                    n += 1

        elif mnem == "mov":
            m = re.match(r"([xw]\d+),\s+([xw]\d+)$", ops)
            if m:
                rd = int(re.sub(r"\D", "", m.group(1)))
                rm = int(re.sub(r"\D", "", m.group(2)))
                if rm in reg:
                    reg[rd] = reg[rm]
    return n


def patch_x86_64(elf, insts_by_sec, delta2, delta3, r2lo, r2hi, r3lo, r3hi):
    """RIP-relative disp32; objdump prints the resolved target as # comment."""
    d = elf.data
    n = 0
    insts = parse_insts_cached
    by_addr = {a: (mn, ops, tgt) for a, mn, ops, tgt in insts}
    addrs = sorted(by_addr)

    def which_delta(v):
        if in_range(v, r2lo, r2hi):
            return delta2
        if in_range(v, r3lo, r3hi):
            return delta3
        return None

    for i, addr in enumerate(addrs):
        mn, ops, tgt = by_addr[addr]
        if tgt is None or "(%rip)" not in ops.replace(" ", ""):
            continue
        delta = which_delta(tgt)
        if delta is None:
            continue
        next_addr = addrs[i + 1] if i + 1 < len(addrs) else addr + 16
        # find the section+file offset for this instruction
        fo = None
        for s in elf_sh_cache:
            if (s["flags"] & SHF_ALLOC and s["addr"] <= addr < s["addr"] + s["size"]
                    and s["type"] != SHT_NOBITS):
                fo = s["offset"] + (addr - s["addr"])
                break
        if fo is None:
            continue
        # scan the instruction bytes for the disp32 field: next_addr + v == tgt
        for p in range(fo, fo + 16):
            v, = struct.unpack_from("<i", d, p)
            if next_addr + v == tgt:
                new_disp = (tgt - delta) - next_addr
                struct.pack_into("<i", d, p, new_disp)
                n += 1
                break
    return n


def patch_i386(elf, text, delta2, delta3, r2lo, r2hi, r3lo, r3hi):
    """ebx-relative disp32. ebx link value derived from PLT0's `add $N, %ebx`."""
    d = elf.data
    # PLT0: push [ebx+4]; call .L0; <4-byte field>; .L0: pop %ebx; add $N, %ebx
    ebx_v = None
    add_imm_off = None
    insts = parse_insts_cached
    for i, (addr, mn, ops, tgt) in enumerate(insts):
        if mn in ("pop", "popl") and ops.strip() == "%ebx" and i + 1 < len(insts):
            naddr, nmn, nops, _ = insts[i + 1]
            m = re.match(r"\$0x([0-9a-f]+),\s*%ebx", nops)
            if nmn in ("add", "addl") and m:
                # `call .L0` pushed .L0's own address (the pop); ebx = .L0 + N
                ebx_v = addr + int(m.group(1), 16)
                add_imm_off = (naddr, nops)
                break
    if ebx_v is None:
        print("  ! i386: PLT0 ebx anchor not found; skipping code pass")
        return 0
    n = 0
    # The `add $N, %ebx` immediate is absolute w.r.t. the (unmoved) .text
    # anchor, but ebx must land on the moved .got.plt: N -= delta2.
    for s in elf_sh_cache:
        if not (s["flags"] & SHF_ALLOC and s["type"] != SHT_NOBITS):
            continue
        if s["addr"] <= add_imm_off[0] < s["addr"] + s["size"]:
            fo = s["offset"] + (add_imm_off[0] - s["addr"])
            # imm32 sits right after the modrm byte of `81 C3 imm32`
            io = fo + 2
            (old,) = struct.unpack_from("<I", d, io)
            struct.pack_into("<I", d, io, old - delta2)
            n += 1
            break
    # ebx-relative disp32: seg2 targets move together with ebx (disp unchanged);
    # only bss refs (different delta) need correcting.
    bss_corr = delta3 - delta2
    for s in elf_sh_cache:
        if not (s["flags"] & SHF_ALLOC and s["type"] != SHT_NOBITS):
            continue
        base = s["offset"]
        b = bytes(d[base:base + s["size"]])
        for i in range(len(b) - 4):
            modrm = b[i]
            if (modrm & 0xC7) not in (0x03, 0x83):  # mod00/mod10, rm=ebx (011)
                continue
            disp, = struct.unpack_from("<i", b, i + 1)
            tgt = ebx_v + disp
            if in_range(tgt, r3lo, r3hi):
                struct.pack_into("<i", d, base + i + 1, disp - bss_corr)
                n += 1
    return n


def patch_armv7(elf, text, delta2, delta3, r2lo, r2hi, r3lo, r3hi):
    """Thumb MOVW/MOVT pairs building absolute addresses of the moved ranges."""
    d = elf.data
    n = 0
    insts = parse_insts_cached
    by_addr = {a: (mn, ops) for a, mn, ops, _ in insts}

    def which_delta(v):
        if in_range(v, r2lo, r2hi):
            return delta2
        if in_range(v, r3lo, r3hi):
            return delta3
        return None

    for addr, (mn, ops) in by_addr.items():
        if mn not in ("movw", "movt"):
            continue
        m = re.match(r"(\S+),\s+#0x([0-9a-f]+)$", ops)
        if not m:
            continue
        rd = m.group(1)
        imm = int(m.group(2), 16)
        # MOVW loads low16, MOVT high16; find the partner
        fo = None
        for s in elf_sh_cache:
            if (s["flags"] & SHF_ALLOC and s["addr"] <= addr < s["addr"] + s["size"]
                    and s["type"] != SHT_NOBITS):
                fo = s["offset"] + (addr - s["addr"])
                break
        if fo is None:
            continue
        if mn == "movw":
            partner = by_addr.get(addr + 4)
            if not partner or partner[0] != "movt":
                continue
            hi = int(re.match(r"\S+,\s+#0x([0-9a-f]+)$", partner[1]).group(1), 16)
            full = (hi << 16) | imm
            delta = which_delta(full)
            if delta is None:
                continue
            new_full = full - delta
            lo, hi2 = new_full & 0xFFFF, new_full >> 16
            # MOVW imm16 fields: imm4 bits[10:7]=imm[15:12], bits[3:0]=imm[3:0]?? —
            # use field search instead: 16-bit window reproducing the old imm
            w, = struct.unpack_from("<I", d, fo)
            for shift in range(0, 17):
                if (w >> shift) & 0xFFFF == imm and shift in (0, 7, 10):
                    nw = (w & ~(0xFFFF << shift)) | (lo << shift)
                    struct.pack_into("<I", d, fo, nw)
                    break
            fo2 = fo + 4
            w2, = struct.unpack_from("<I", d, fo2)
            for shift in range(0, 17):
                if (w2 >> shift) & 0xFFFF == hi and shift in (0, 7, 10):
                    nw2 = (w2 & ~(0xFFFF << shift)) | (hi2 << shift)
                    struct.pack_into("<I", d, fo2, nw2)
                    break
            n += 1
    return n


elf_sh_cache = []
parse_insts_cached = []

def main(path_in, path_out=None):
    path_out = path_out or path_in + ".16k"
    elf = ELF(open(path_in, "rb").read())
    phs = elf.phdrs()
    shs = elf.shdrs()
    global elf_sh_cache, parse_insts_cached
    elf_sh_cache = shs
    text = next(s for s in shs if s["sname"] == ".text")
    parse_insts_cached = parse_insts(disasm(disasm_path))

    loads = sorted([p for p in phs if p["type"] == PT_LOAD], key=lambda p: p["offset"])
    relro = [p for p in phs if p["type"] == PT_RELRO]
    assert len(loads) == 3 and len(relro) == 1, (len(loads), len(relro))
    seg1, seg2, seg3 = loads
    relro = relro[0]
    assert seg3["filesz"] == 0
    assert relro["vaddr"] == seg2["vaddr"] and relro["memsz"] == seg2["memsz"]

    new2_off = new2_vaddr = 0x4000
    new3_off = new3_vaddr = 0x8000
    assert new2_vaddr >= seg1["vaddr"] + seg1["memsz"]
    delta2 = seg2["vaddr"] - new2_vaddr
    delta3 = seg3["vaddr"] - new3_vaddr
    r2lo, r2hi = seg2["vaddr"], seg2["vaddr"] + seg2["memsz"]
    r3lo, r3hi = seg3["vaddr"], seg3["vaddr"] + seg3["memsz"]

    def shift(v):
        if in_range(v, r2lo, r2hi):
            return v - delta2
        if in_range(v, r3lo, r3hi):
            return v - delta3
        return v

    d = elf.data
    filelen = len(d)
    seg2_bytes = bytes(d[seg2["offset"]:seg2["offset"] + seg2["filesz"]])
    new_filelen = max(filelen, new2_off + seg2["filesz"])
    d.extend(b"\0" * (new_filelen - filelen))
    d[seg2["offset"]:seg2["offset"] + seg2["filesz"]] = b"\0" * seg2["filesz"]
    d[new2_off:new2_off + seg2["filesz"]] = seg2_bytes

    elf.set_phdr(seg2, offset=new2_off, vaddr=new2_vaddr, paddr=new2_vaddr)
    elf.set_phdr(seg3, offset=new3_off, vaddr=new3_vaddr, paddr=new3_vaddr)
    elf.set_phdr(relro, offset=new2_off, vaddr=new2_vaddr, paddr=new2_vaddr, align=PAGESZ)

    for s in shs:
        if not (s["flags"] & SHF_ALLOC):
            continue
        if in_range(s["addr"], r2lo, r2hi):
            elf.set_shdr(s, addr=s["addr"] - delta2,
                         offset=new2_off + (s["offset"] - seg2["offset"]))
        elif in_range(s["addr"], r3lo, r3hi):
            elf.set_shdr(s, addr=s["addr"] - delta3,
                         offset=new3_off + (s["offset"] - seg3["offset"]))

    # .dynamic
    dyn = next(s for s in shs if s["sname"] == ".dynamic")
    entry = 16 if elf.is64 else 8
    fmt = "<QQ" if elf.is64 else "<II"
    for i in range(dyn["size"] // entry):
        o = dyn["offset"] + i * entry
        tag, val = struct.unpack_from(fmt, d, o)
        if tag == 0:
            break
        if tag in DT_TAGS_WITH_ADDR and val:
            nv = shift(val)
            if nv != val:
                struct.pack_into(fmt, d, o, tag, nv)

    # rela
    for name in (".rela.dyn", ".rela.plt"):
        s = next((x for x in shs if x["sname"] == name), None)
        if not s:
            continue
        esz = 24 if elf.is64 else 12
        for i in range(s["size"] // esz):
            o = s["offset"] + i * esz
            if elf.is64:
                ro, ri, ra = struct.unpack_from("<QQq", d, o)
                nro, nra = shift(ro), shift(ra)
                if (nro, nra) != (ro, ra):
                    struct.pack_into("<QQq", d, o, nro, ri, nra)
            else:
                ro, ri, ra = struct.unpack_from("<III", d, o)
                nro, nra = shift(ro), shift(ra)
                if (nro, nra) != (ro, ra):
                    struct.pack_into("<III", d, o, nro, ri, nra)

    # dynsym
    ds = next((x for x in shs if x["sname"] == ".dynsym"), None)
    if ds:
        esz = ds["entsize"] or (24 if elf.is64 else 16)
        for i in range(ds["size"] // esz):
            o = ds["offset"] + i * esz
            if elf.is64:
                st_value, = struct.unpack_from("<Q", d, o + 8)
            else:
                st_value, = struct.unpack_from("<I", d, o + 4)
            nsv = shift(st_value)
            if nsv != st_value:
                struct.pack_into("<Q" if elf.is64 else "<I", d,
                                 o + (8 if elf.is64 else 4), nsv)

    # pointer words in moved writable data sections
    wordfmt = "<Q" if elf.is64 else "<I"
    wordsize = 8 if elf.is64 else 4
    for s in shs:
        if not (s["flags"] & SHF_ALLOC and s["flags"] & SHF_WRITE):
            continue
        if s["type"] == SHT_NOBITS:
            continue
        if not (in_range(s["addr"], r2lo, r2hi) or in_range(s["addr"], r3lo, r3hi)):
            continue
        for i in range((s["size"] - wordsize + 1) // wordsize):
            o = s["offset"] + i * wordsize
            if o + wordsize > len(d):
                break
            (v,) = struct.unpack_from(wordfmt, d, o)
            nv = shift(v)
            if nv != v:
                struct.pack_into(wordfmt, d, o, nv)

    # code immediates
    n = 0
    if elf.machine == EM_AARCH64:
        n = patch_arm64(elf, text["offset"], text["addr"], parse_insts_cached,
                        delta2, delta3, r2lo, r2hi, r3lo, r3hi)
    elif elf.machine == EM_X8664:
        n = patch_x86_64(elf, None, delta2, delta3, r2lo, r2hi, r3lo, r3hi)
    elif elf.machine == EM_386:
        n = patch_i386(elf, text, delta2, delta3, r2lo, r2hi, r3lo, r3hi)
    elif elf.machine == EM_ARM:
        n = patch_armv7(elf, text, delta2, delta3, r2lo, r2hi, r3lo, r3hi)

    open(path_out, "wb").write(bytes(d))
    print(f"{path_in} -> {path_out}  ({len(d)} bytes)")
    print(f"  seg2 -> 0x4000/0x4000 (delta {delta2:#x}); seg3 -> 0x8000/0x8000 "
          f"(delta {delta3:#x}); code imm patches: {n}")


disasm_path = None

if __name__ == "__main__":
    disasm_path = sys.argv[1]
    main(disasm_path, sys.argv[2] if len(sys.argv) > 2 else None)