# jniLibs overrides

## `libandroidx.graphics.path.so` — 16 KB page relink

`androidx.graphics:graphics-path:1.1.0` (pulled in by Compose `ui-util`; the
only consumer is `AndroidPathIterator` in `ui-graphics`) ships a prebuilt
`libandroidx.graphics.path.so` linked with pre-r27 lld defaults:

- the RW LOAD segment + `PT_GNU_RELRO` sit at file offset `0x1b40` / vaddr
  `0x5b40` — 16 KB-congruent but not 16 KB-aligned, and
- a stray zero-filesz `PT_LOAD` for `.bss` floats at vaddr `0x9ed8`, a LOAD
  segment whose vaddr is not aligned to its own `0x4000` alignment.

16 KB checkers (AGP's report, the install-time `PageSizeMismatchDialog`,
GrapheneOS) flag it; the dialog has no message for this class and prints
"unknown error". No newer graphics-path exists (1.1.0 is the last release),
so the four ABI binaries here are ELF-relinked by the repo tooling:

```sh
# regenerate after a graphics-path bump (or when the AAR changes):
mkdir -p /tmp/gp && cd /tmp/gp
unzip -j <graphics-path AAR> 'jni/<abi>/*'        # per ABI
python3 tools/relink16k.py lib/<abi>/libandroidx.graphics.path.so out.so
python3 tools/verify16k.py lib/<abi>/libandroidx.graphics.path.so out.so
cp out.so <repo>/app/src/main/jniLibs/<abi>/libandroidx.graphics.path.so
```

`tools/relink16k.py` moves the RW segment + RELRO to `0x4000/0x4000` and the
bss LOAD to `0x8000/0x8000`, then rewrites every in-file reference: program
headers, `.dynamic` (PLTGOT/FINI_ARRAY), `.rela.dyn`/`.rela.plt`
(`r_offset`/`r_addend`), `.dynsym`, pointer words in moved data sections,
section headers, and code immediates (aarch64 ADR/ADRP chains with
register tracking, x86-64 RIP-relative disp32, i386 `add $N,%ebx` anchor +
ebx-relative disp32). `tools/verify16k.py` proves Google's segment/RELRO
rules hold and no reference to the old addresses survives.

App-level `jniLibs` take merge priority over the AAR's copy, so the patched
binaries ship in the APK for all variants (debug + release).

The other bundled library, `libdatastore_shared_counter.so` (DataStore's
`MultiProcessCoordinator`), is fixed by the **datastore 1.3.0** bump: its
RELRO ends at `0xc000` (16 KB-aligned and a LOAD suffix), unlike 1.2.0 whose
RELRO ended at `0xd000`. See AOSP issue 476745201.