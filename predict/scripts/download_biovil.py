"""Tải file BioViL-T (bộ mã hoá ảnh) về đúng chỗ service AI cần.

File này của Microsoft, công khai trên Hugging Face (~105 MB, vượt giới hạn 100 MB của GitHub nên không nằm trong repo).
Script kiểm sha256 sau khi tải; file đã có và đúng hash thì bỏ qua.

Chạy trong thư mục predict/:
    python scripts/download_biovil.py
"""
import hashlib
import sys
import urllib.request
from pathlib import Path

URL = "https://huggingface.co/microsoft/BiomedVLP-BioViL-T/resolve/main/biovil_t_image_model_proj_size_128.pt"
SHA256 = "b2399d73dc2a68b9f3a1950e864ae0ecd24093fb07aa459d7e65807ebdc0fb77"
DICH = Path(__file__).resolve().parent.parent / "ml" / "pg" / "biovil_t_image_model_proj_size_128.pt"


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for khoi in iter(lambda: f.read(1 << 20), b""):
            h.update(khoi)
    return h.hexdigest()


def main() -> int:
    if DICH.exists() and sha256_file(DICH) == SHA256:
        print(f"Đã có {DICH.name}, đúng sha256. Bỏ qua.")
        return 0

    DICH.parent.mkdir(parents=True, exist_ok=True)
    tam = DICH.with_suffix(".pt.tmp")
    print(f"Tải {DICH.name} (~105 MB) từ Hugging Face ...")
    urllib.request.urlretrieve(URL, tam)

    if sha256_file(tam) != SHA256:
        tam.unlink(missing_ok=True)
        print("LỖI: sha256 của file tải về không khớp, đã xoá file tạm.", file=sys.stderr)
        return 1

    tam.replace(DICH)
    print(f"Xong: {DICH}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
