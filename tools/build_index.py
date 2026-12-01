import glob, gzip, json, os, re, subprocess
from multiprocessing import Pool

def pages(pdf):
    out = subprocess.run(["pdfinfo", pdf], capture_output=True, text=True).stdout
    return int(re.search(r"Pages:\s+(\d+)", out).group(1))

def ocr(args):
    pdf, p = args
    img = subprocess.run(["pdftoppm", "-r", "150", "-gray", "-f", str(p), "-l", str(p), pdf, "-"],
                         capture_output=True).stdout
    t = subprocess.run(["tesseract", "stdin", "stdout", "-l", "rus+eng", "--psm", "6"],
                       input=img, capture_output=True).stdout.decode("utf8", "ignore")
    return pdf, p, t

if __name__ == "__main__":
    jobs = [(f, p) for f in sorted(glob.glob("books/*.pdf")) for p in range(1, pages(f) + 1)]
    chunks = []
    with Pool(os.cpu_count()) as pool:
        for pdf, p, t in pool.imap(ocr, jobs, chunksize=4):
            t = re.sub(r"[ \t]+", " ", t).strip()
            book = os.path.basename(pdf)[:-4]
            for i in range(0, len(t), 700):
                piece = t[i:i + 800]
                if len(piece) > 80:
                    chunks.append({"b": book, "p": p, "t": piece})
    os.makedirs("rag", exist_ok=True)
    with gzip.open("rag/index.json.gz", "wt", encoding="utf8") as f:
        json.dump(chunks, f, ensure_ascii=False)
    print("chunks:", len(chunks))
