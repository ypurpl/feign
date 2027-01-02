#!/usr/bin/env python3
"""Verify a relink16k.py output.

Usage: verify16k.py ORIG.so PATCHED.so [...]

  1. every PT_LOAD in PATCHED: p_align >= 0x4000, p_offset % 0x4000 == 0,
     p_vaddr % 0x4000 == 0, (p_vaddr - p_offset) % 0x4000 == 0
  2. PT_GNU_RELRO: absent, or (vaddr+memsz) % 0x4000 == 0, or an exact suffix
     of its LOAD segment (Google's documented rules)
  3. no stale reference to ORIG's segment ranges (taken from the original
     phdrs): .dynamic address tags, .rela r_offset/r_addend, .dynsym st_value,
     pointer words in moved data sections, and code immediates — adr/adrp
     (+tracked add/ldr/mov) on aarch64, rip-relative on x86-64, ebx-relative
     disp32 + the `add $N,%ebx` anchor on i386, movw+movt pairs on armeabi-v7a
"""

import os
import re
import struct
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import relink16k as R

PAGESZ = 0x4000
CODE_SECTIONS = {".text", ".plt", ".text.startup", ".iplt"}


def main(orig_path, path):
    elf_o = R.ELF(open(orig_path, "rb").read())
    elf = R.ELF(open(path, "rb").read())
    d = elf.data
    phs = elf.phdrs()
    shs = elf.shdrs()
    R.elf_sh_cache = shs
    msgs = []

    # old ranges from the original phdrs
    oloads = sorted([p for p in elf_o.phdrs() if p["type"] == R.PT_LOAD],
                    key=lambda p: p["offset"])
    old2 = oloads[1]
    old3 = oloads[2] if len(oloads) > 2 and oloads[2]["filesz"] == 0 else None
    r2lo, r2hi = old2["vaddr"], old2["vaddr"] + old2["memsz"]
    r3lo = r3hi = None
    if old3:
        r3lo, r3hi = old3["vaddr"], old3["vaddr"] + old3["memsz"]

    def stale(v):
        if r2lo <= v < r2hi:
            return True
        return r3lo is not None and r3lo <= v < r3hi

    # --- 1/2: segment rules ---
    loads = [p for p in phs if p["type"] == R.PT_LOAD]
    relro = [p for p in phs if p["type"] == R.PT_RELRO]
    for p in loads:
        if p["align"] < PAGESZ:
            msgs.append(f"LOAD align {p['align']:#x} < 0x4000")
        if p["offset"] % PAGESZ:
            msgs.append(f"LOAD off {p['offset']:#x} not 16K-aligned")
        if p["vaddr"] % PAGESZ:
            msgs.append(f"LOAD vaddr {p['vaddr']:#x} not 16K-aligned")
        if (p["vaddr"] - p["offset"]) % PAGESZ:
            msgs.append(f"LOAD {p['vaddr']:#x}/{p['offset']:#x} not congruent")
    for rl in relro:
        end = rl["vaddr"] + rl["memsz"]
        suffix = any(p["vaddr"] + p["memsz"] == end for p in loads)
        if end % PAGESZ and not suffix:
            msgs.append(f"RELRO end {end:#x} not 16K-aligned and not LOAD suffix")

    # --- 3a: data references ---
    dyn = next(s for s in shs if s["sname"] == ".dynamic")
    entry = 16 if elf.is64 else 8
    fmt = "<QQ" if elf.is64 else "<II"
    for i in range(dyn["size"] // entry):
        o = dyn["offset"] + i * entry
        tag, val = struct.unpack_from(fmt, d, o)
        if tag == 0:
            break
        if tag in R.DT_TAGS_WITH_ADDR and val and stale(val):
            msgs.append(f".dynamic tag {tag:#x} -> {val:#x} stale")
    for name in (".rela.dyn", ".rela.plt"):
        s = next((x for x in shs if x["sname"] == name), None)
        if not s:
            continue
        esz = 24 if elf.is64 else 12
        for i in range(s["size"] // esz):
            o = s["offset"] + i * esz
            if elf.is64:
                ro, ri, ra = struct.unpack_from("<QQq", d, o)
            else:
                ro, ri, ra = struct.unpack_from("<III", d, o)
            if stale(ro):
                msgs.append(f"{name}[{i}] r_offset {ro:#x} stale")
            if stale(ra):
                msgs.append(f"{name}[{i}] r_addend {ra:#x} stale")
    ds = next((x for x in shs if x["sname"] == ".dynsym"), None)
    if ds:
        esz = ds["entsize"] or (24 if elf.is64 else 16)
        for i in range(ds["size"] // esz):
            o = ds["offset"] + i * esz
            sv, = struct.unpack_from("<Q" if elf.is64 else "<I", d,
                                     o + (8 if elf.is64 else 4))
            if stale(sv):
                msgs.append(f".dynsym[{i}] st_value {sv:#x} stale")
    wordsize = 8 if elf.is64 else 4
    for s in shs:
        if not (s["flags"] & R.SHF_ALLOC and s["flags"] & R.SHF_WRITE):
            continue
        if s["type"] == R.SHT_NOBITS or s["type"] == 6:
            continue
        for i in range((s["size"] - wordsize + 1) // wordsize):
            o = s["offset"] + i * wordsize
            if o + wordsize > len(d):
                break
            (v,) = struct.unpack_from("<Q" if elf.is64 else "<I", d, o)
            if stale(v):
                msgs.append(f"{s['sname']}+{i * wordsize:#x} word {v:#x} stale")

    # --- 3b: code references ---
    disasm = subprocess.run(["llvm-objdump", "-d", "--no-show-raw-insn", path],
                            capture_output=True, text=True, check=True).stdout
    insts = R.parse_insts(disasm)
    by_addr = {a: (mn, ops, tgt) for a, mn, ops, tgt in insts}
    addrs = sorted(by_addr)
    em = elf.machine

    if em == R.EM_AARCH64:
        reg = {}
        for i, addr in enumerate(addrs):
            mn, ops, tgt = by_addr[addr]
            if mn in ("adrp", "adr"):
                m = re.match(r"([xw]\d+),\s+(0x[0-9a-f]+)", ops)
                t = int(m.group(2), 16)
                rd = int(re.sub(r"\D", "", m.group(1)))
                if mn == "adrp":
                    if any(stale(t + k) for k in range(0, 0x1000, 0x100)):
                        msgs.append(f"adrp @{addr:#x} page {t:#x} stale")
                    reg[rd] = None if any(stale(t + k) for k in range(0, 0x1000, 0x100)) else t
                else:
                    if stale(t):
                        msgs.append(f"adr @{addr:#x} target {t:#x} stale")
                    reg[rd] = None if stale(t) else t
            elif mn in ("add", "sub"):
                m = re.match(r"([xw]\d+),\s+([xw]\d+),\s+#0x([0-9a-f]+)", ops)
                if m:
                    rd = int(re.sub(r"\D", "", m.group(1)))
                    rn = int(re.sub(r"\D", "", m.group(2)))
                    imm = int(m.group(3), 16)
                    if rn in reg and reg[rn] is not None and rd == rn:
                        if stale(reg[rn] + imm):
                            msgs.append(f"{mn} @{addr:#x} -> {reg[rn] + imm:#x} stale")
                        reg[rd] = reg[rn] + imm
            elif mn.startswith(("ldr", "str")):
                m = re.match(r"[xw]\d+,\s+\[([xw]\d+),\s+#0x([0-9a-f]+)\]", ops)
                if m:
                    rn = int(re.sub(r"\D", "", m.group(1)))
                    imm = int(m.group(2), 16)  # byte offset
                    if rn in reg and reg[rn] is not None and stale(reg[rn] + imm):
                        msgs.append(f"{mn} @{addr:#x} -> {reg[rn] + imm:#x} stale")
            elif mn == "mov":
                m = re.match(r"([xw]\d+),\s+([xw]\d+)$", ops)
                if m:
                    rd = int(re.sub(r"\D", "", m.group(1)))
                    rm = int(re.sub(r"\D", "", m.group(2)))
                    reg[rd] = reg.get(rm)
    elif em == R.EM_X8664:
        for addr in addrs:
            mn, ops, tgt = by_addr[addr]
            if tgt is not None and "(%rip)" in ops.replace(" ", "") and stale(tgt):
                msgs.append(f"rip ref @{addr:#x} -> {tgt:#x} stale")
    elif em == R.EM_386:
        ebx_v = None
        add_ok = False
        for i, (addr, mn, ops, tgt) in enumerate(insts):
            if mn in ("pop", "popl") and ops.strip() == "%ebx" and i + 1 < len(insts):
                naddr, nmn, nops, _ = insts[i + 1]
                m = re.match(r"\$0x([0-9a-f]+),\s*%ebx", nops)
                if nmn in ("add", "addl") and m:
                    ebx_v = addr + int(m.group(1), 16)
                    add_ok = True
                    break
        if not add_ok:
            msgs.append("i386: ebx anchor not found")
        else:
            for s in shs:
                if s["sname"] not in CODE_SECTIONS:
                    continue
                b = bytes(d[s["offset"]:s["offset"] + s["size"]])
                for i in range(len(b) - 4):
                    if (b[i] & 0xC7) not in (0x03, 0x83):
                        continue
                    disp, = struct.unpack_from("<i", b, i + 1)
                    t = ebx_v + disp
                    if stale(t):
                        msgs.append(f"ebx ref @{s['addr'] + i:#x} -> {t:#x} stale")
    elif em == R.EM_ARM:
        for i, (addr, mn, ops, tgt) in enumerate(insts):
            if mn not in ("movw", "movwhs", "movwls"):
                continue
            m = re.match(r"(\S+),\s+#0x([0-9a-f]+)$", ops)
            if not m:
                continue
            nxt = by_addr.get(addr + 2)
            if not nxt or nxt[0] not in ("movt", "movths", "movtls"):
                continue
            m2 = re.match(r"(\S+),\s+#0x([0-9a-f]+)$", nxt[1])
            if not m2:
                continue
            full = (int(m2.group(2), 16) << 16) | int(m.group(2), 16)
            if stale(full):
                msgs.append(f"movw/movt @{addr:#x} -> {full:#x} stale")

    name = os.path.basename(path)
    if msgs:
        print(f"FAIL {name}")
        for m in msgs:
            print(f"  - {m}")
        return 1
    print(f"OK   {name}  (old ranges: {r2lo:#x}..{r2hi:#x}"
          + (f", {r3lo:#x}..{r3hi:#x})" if r3lo is not None else ")"))
    return 0


if __name__ == "__main__":
    args = sys.argv[1:]
    rc = 0
    for i in range(0, len(args), 2):
        rc |= main(args[i], args[i + 1])
    sys.exit(rc)