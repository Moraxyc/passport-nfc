#!/usr/bin/env python3
"""Update app/src/main/assets/masterList from German BSI or a local ICAO file."""

from __future__ import annotations

import argparse
import base64
import hashlib
import io
import os
import subprocess
import sys
import tempfile
import urllib.request
import zipfile
from pathlib import Path

BSI_URL = (
    "https://www.bsi.bund.de/SharedDocs/Downloads/DE/BSI/ElekAusweise/CSCA/"
    "GermanMasterList.zip?__blob=publicationFile"
)
DEFAULT_OUTPUT = Path("app/src/main/assets/masterList")
LDIF_ATTRS = ("pkdMasterListContent::", "pkdMasterListContent;binary::", "CscaMasterListData::")


def read_tlv(buf: bytes, pos: int) -> tuple[int, int, int]:
    if pos + 2 > len(buf):
        raise ValueError("Truncated DER element")
    tag = buf[pos]
    first = buf[pos + 1]
    if first & 0x80:
        n = first & 0x7F
        if n == 0 or pos + 2 + n > len(buf):
            raise ValueError("Invalid DER length")
        length = int.from_bytes(buf[pos + 2 : pos + 2 + n], "big")
        header = 2 + n
    else:
        length = first
        header = 2
    end = pos + header + length
    if end > len(buf):
        raise ValueError("DER element exceeds buffer")
    return tag, pos + header, end


def parse_master_list_certs(der: bytes) -> list[bytes]:
    """Validate DER CscaMasterList and return individual DER certificate bytes."""
    tag, content, end = read_tlv(der, 0)
    if tag != 0x30 or end != len(der):
        raise ValueError("Expected top-level ASN.1 SEQUENCE")
    v_tag, _, pos = read_tlv(der, content)
    if v_tag != 0x02:
        raise ValueError("Expected INTEGER version field")
    s_tag, set_pos, set_end = read_tlv(der, pos)
    if s_tag != 0x31 or set_end != end:
        raise ValueError("Expected SET OF Certificate")
    certs: list[bytes] = []
    cur = set_pos
    while cur < set_end:
        c_tag, _, c_end = read_tlv(der, cur)
        if c_tag != 0x30:
            raise ValueError(f"Expected Certificate SEQUENCE, got tag 0x{c_tag:02x}")
        certs.append(der[cur:c_end])
        cur = c_end
    return certs


def verify_cms(cms_der: bytes) -> bytes:
    proc = subprocess.run(
        ["openssl", "cms", "-inform", "DER", "-verify", "-noverify"],
        input=cms_der,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
        check=False,
    )
    if proc.returncode != 0 or not proc.stdout:
        err = proc.stderr.decode("utf-8", errors="replace").strip()
        raise RuntimeError(f"openssl cms verify failed: {err}")
    return proc.stdout


def extract_from_bsi(url: str) -> list[bytes]:
    req = urllib.request.Request(url, headers={"User-Agent": "passport-reader-masterlist/1"})
    with urllib.request.urlopen(req, timeout=60) as resp:
        zip_bytes = resp.read()
    with zipfile.ZipFile(io.BytesIO(zip_bytes)) as zf:
        candidates = [n for n in zf.namelist() if not n.endswith("/")]
        if not candidates:
            raise RuntimeError("BSI ZIP archive is empty")
        ml_entries = [n for n in candidates if n.lower().endswith(".ml")]
        entry = ml_entries[0] if ml_entries else candidates[0]
        return [zf.read(entry)]


def extract_from_ldif(path: Path) -> list[bytes]:
    cms_blobs: list[bytes] = []
    collecting = False
    chunks: list[str] = []
    with path.open("r", encoding="utf-8", errors="replace") as fh:
        for raw in fh:
            line = raw.rstrip("\r\n")
            if collecting and line.startswith(" "):
                chunks.append(line[1:])
                continue
            if collecting:
                cms_blobs.append(base64.b64decode("".join(chunks)))
                chunks = []
                collecting = False
            for prefix in LDIF_ATTRS:
                if line.startswith(prefix):
                    chunks = [line[len(prefix) :].strip()]
                    collecting = True
                    break
        if collecting and chunks:
            cms_blobs.append(base64.b64decode("".join(chunks)))
    if not cms_blobs:
        raise RuntimeError(f"No master list entries found in LDIF: {path}")
    return cms_blobs


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    src = parser.add_mutually_exclusive_group(required=True)
    src.add_argument("--source", choices=["bsi"], help="Download official master list")
    src.add_argument("--input", type=Path, help="Local ICAO .ml or .ldif file")
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    parser.add_argument("--min-certs", type=int, default=500)
    args = parser.parse_args()

    is_ldif = False
    if args.source == "bsi":
        cms_blobs = extract_from_bsi(BSI_URL)
    else:
        path: Path = args.input
        if path.suffix.lower() == ".ldif":
            is_ldif = True
            cms_blobs = extract_from_ldif(path)
        else:
            cms_blobs = [path.read_bytes()]

    payloads: list[bytes] = []
    fingerprints: set[bytes] = set()
    total_certs = 0

    for idx, blob in enumerate(cms_blobs, start=1):
        try:
            payload = verify_cms(blob)
            certs = parse_master_list_certs(payload)
        except Exception as exc:
            if is_ldif:
                print(f"Skipping LDIF entry {idx}: {exc}", file=sys.stderr)
                continue
            raise
        payloads.append(payload)
        total_certs += len(certs)
        for cert in certs:
            fingerprints.add(hashlib.sha256(cert).digest())

    if len(fingerprints) < args.min_certs:
        raise RuntimeError(
            f"Too few unique certificates ({len(fingerprints)} < {args.min_certs})"
        )

    args.output.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(dir=args.output.parent, prefix=".masterList.")
    try:
        with os.fdopen(fd, "wb") as out:
            for payload in payloads:
                out.write(payload)
        os.replace(tmp_name, args.output)
    except Exception:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)
        raise

    print(
        f"Wrote {args.output} ({args.output.stat().st_size} bytes, "
        f"{len(payloads)} list(s), {len(fingerprints)} unique / {total_certs} total certs)"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
