#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Checks words are in a Vosk model's vocabulary.

Usage: check-vocab.py <model-dir> <word> [<word> ...]

Small Vosk models carry no words.txt: the vocabulary is the output symbol table
embedded in Gr.fst (OpenFst binary). Exit 1 if any word is missing.
"""
import os
import struct
import sys

SYMTAB_MAGIC = struct.pack("<i", 2125658996)


def symbol_tables(data):
    """Yields the symbol lists of every OpenFst symbol table in data."""
    idx = data.find(SYMTAB_MAGIC)
    while idx != -1:
        p = idx + 4
        (name_len,) = struct.unpack_from("<i", data, p)
        p += 4 + name_len + 8  # name, available key
        (size,) = struct.unpack_from("<q", data, p)
        p += 8
        symbols = []
        for _ in range(size):
            (n,) = struct.unpack_from("<i", data, p)
            p += 4
            symbols.append(data[p:p + n].decode("utf-8", "replace"))
            p += n + 8  # symbol, key
        yield symbols
        idx = data.find(SYMTAB_MAGIC, p)


def main(argv):
    if len(argv) < 3:
        print(__doc__.strip(), file=sys.stderr)
        return 2
    model, words = argv[1], argv[2:]
    fst = next((p for p in (os.path.join(model, "graph", "Gr.fst"), os.path.join(model, "Gr.fst")) if os.path.exists(p)), None)
    if fst is None:
        print(f"no Gr.fst in {model}", file=sys.stderr)
        return 2
    with open(fst, "rb") as f:
        tables = list(symbol_tables(f.read()))
    if not tables:
        print(f"no symbol table in {fst}", file=sys.stderr)
        return 2
    vocab = set(tables[-1])
    missing = [w for w in words if w not in vocab]
    for w in words:
        print(f"  {'ok ' if w in vocab else 'MISSING'} {w}")
    if missing:
        print(f"not in the vocabulary of {model} ({len(vocab)} words): {' '.join(missing)}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
