#!/usr/bin/env python3
"""OCR-05 accuracy benchmark for the Ward 6 Bengali voter-list OCR pipeline.

Renders synthetic (non-identifying) Bengali voter-list pages at the resolution the app uses for its
OCR pass (1600 px wide), degrades them like phone scans, runs desktop Tesseract 5.5 with the exact
traineddata shipped in app/src/main/assets/tessdata and the same engine settings as the app
(`ben+eng`, OEM 1, PSM 4), rebuilds words -> columns -> lines the way the app's OcrPageAssembler
does, and reports per-line CER/WER plus exact field recall.

Usage:
  python3 tools/ocr_benchmark.py --font app/src/main/res/font/hind_siliguri.ttf \
      --tessdata-dir app/src/main/assets/tessdata --out docs/qa/evidence/ocr_benchmark_results.json \
      [--compare-dir /tmp/tessdata_fast --compare-label tessdata_fast]
"""
import argparse
import csv

import json
import os
import random
import re
import subprocess
import sys
import tempfile
import time
import unicodedata
from statistics import mean

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

# Synthetic, non-identifying vocabulary (same spirit as the in-app fixtures).
GIVEN = ["আব্দুল করিম", "ফাতেমা খাতুন", "আমিনা বেগম", "মোঃ সালাম", "রহিমা আক্তার",
         "জসিম উদ্দিন", "হালিমা খাতুন", "নুর ইসলাম", "সালেহ আহমেদ", "রুকসানা বেগম",
         "শামসুন নাহার", "মোঃ ইউনুস", "জোহরা খাতুন", "হাজী আবদুল গণি", "আক্কাস আলী", "সাবেরা খাতুন"]
GUARDIANS = ["নুর ইসলাম", "আমেনা খাতুন", "হাবিবুর রহমান", "জসিম উদ্দিন", "সালমা খাতুন",
             "আব্দুল রহমান", "মোঃ আলী", "রহিমা বেগম", "আক্কাস আলী", "মোসাঃ ফরিদা"]
AREAS = ["উত্তর পাড়া", "দক্ষিণ পাড়া", "পূর্ব মহল্লা", "বাড়ীখালী", "পদুঘর", "উলাক"]
BN_DIGITS = str.maketrans("0123456789", "০১২৩৪৫৬৭৮৯")

# App OCR render: PdfProcessor.OCR_TARGET_WIDTH_PX = 1600 for a portrait A4 page (595x842 pt -> 1600x2265).
PAGE_W, PAGE_H = 1600, 2265
COLUMNS = 2
RECORDS_PER_COLUMN = 8
FONT_PX = 35          # ~ 10.5 pt body text at the app's render scale
LINE_PX = 48
RECORD_GAP_PX = 40
GUTTER_X = PAGE_W // 2
SAME_LINE_BAND = 0.35  # OcrPageAssembler.SAME_LINE_BAND
PSM = 4               # BengaliOcrEngine.PAGE_SEG_MODE (PSM_SINGLE_COLUMN)


def bn(num: int) -> str:
    return str(num).translate(BN_DIGITS)


def render_page(seed: int, font_path: str, serial_style: str):
    """Returns (PIL image, truth records). serial_style: 'ascii' (W6-101) or 'bn' (ক্রমিক ১০১)."""
    rng = random.Random(seed)
    font = ImageFont.truetype(font_path, FONT_PX)
    heading = ImageFont.truetype(font_path, FONT_PX + 8)
    img = Image.new("L", (PAGE_W, PAGE_H), 255)
    d = ImageDraw.Draw(img)
    d.text((60, 48), "৬ নং ওয়ার্ড ভোটার তালিকা (নমুনা)", font=heading, fill=0, direction="ltr", language="bn")
    col_w = (PAGE_W - 180) // COLUMNS
    records = []
    for c in range(COLUMNS):
        x = 90 + c * col_w
        y = 150
        for _ in range(RECORDS_PER_COLUMN):
            serial = rng.randrange(100, 999)
            name, guardian, holding, area = rng.choice(GIVEN), rng.choice(GUARDIANS), rng.randrange(1, 99), rng.choice(AREAS)
            serial_text = f"W6-{serial}" if serial_style == "ascii" else f"ক্রমিক: {bn(serial)}"
            lines = [serial_text, f"নাম: {name}", f"পিতা: {guardian}", f"বাড়ি: হোল্ডিং-{bn(holding)}", f"এলাকা: {area}"]
            for ln in lines:
                d.text((x, y), ln, font=font, fill=0, direction="ltr", language="bn")
                y += LINE_PX
            y += RECORD_GAP_PX
            records.append({"column": c, "lines": lines, "serial": serial_text, "name": name, "guardian": guardian,
                            "holding": f"হোল্ডিং-{bn(holding)}", "area": area})
    return img, records


def degrade(img: Image.Image, variant: str) -> Image.Image:
    """clean: as rendered. scan: 0.6 deg skew + blur + sensor noise. lowres: 2/3 resolution upscaled."""
    if variant == "clean":
        return img
    if variant == "scan":
        img = img.rotate(0.6, resample=Image.BICUBIC, fillcolor=255)
        arr = np.asarray(img.filter(ImageFilter.GaussianBlur(0.8))).astype(np.int16)
        arr = arr + np.random.default_rng(7).normal(0, 9, arr.shape).astype(np.int16)
        img = Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8))
    elif variant == "lowres":
        small = img.resize((PAGE_W * 2 // 3, PAGE_H * 2 // 3), Image.LANCZOS)
        img = small.resize((PAGE_W, PAGE_H), Image.BICUBIC)
    else:
        raise SystemExit(f"unknown variant {variant}")
    with tempfile.NamedTemporaryFile(suffix=".jpg", delete=False) as f:
        path = f.name
    img.save(path, "JPEG", quality=62)
    reloaded = Image.open(path)
    reloaded.load()
    os.unlink(path)
    return reloaded


def run_tesseract_tsv(img: Image.Image, tessdata_dir: str, psm: int = PSM):
    """Same engine settings as BengaliOcrEngine: ben+eng, OEM LSTM only, PSM 4 (single column). Returns (words, seconds).

    `--tessdata-dir` also relocates Tesseract's `configs/` folder, so the `tsv` config is not
    available there; TSV output is requested with `-c tessedit_create_tsv=1` into a file instead.
    """
    tmpdir = tempfile.mkdtemp(prefix="ocr-bench-")
    base = os.path.join(tmpdir, "page")
    img_path = base + ".png"
    img.save(img_path, "PNG")
    try:
        started = time.time()
        out = subprocess.run(
            ["tesseract", img_path, base, "--tessdata-dir", tessdata_dir, "-l", "ben+eng", "--oem", "1", "--psm", str(psm),
             "-c", "tessedit_create_tsv=1"],
            capture_output=True, text=True, check=False, timeout=600,
        )
        elapsed = time.time() - started
        if out.returncode != 0:
            print("tesseract stderr:", out.stderr[:400], file=sys.stderr)
        tsv_path = base + ".tsv"
        if not os.path.exists(tsv_path):
            print("tesseract produced no TSV:", out.stderr[:400], file=sys.stderr)
            return [], elapsed
        with open(tsv_path, encoding="utf-8") as f:
            rows = list(csv.DictReader(f, delimiter="\t", quoting=csv.QUOTE_NONE))
        words = []
        for row in rows:
            if row.get("level") != "5":
                continue
            text = (row.get("text") or "").strip()
            if not text:
                continue
            words.append({"text": text, "left": int(row["left"]), "top": int(row["top"]),
                          "right": int(row["left"]) + int(row["width"]), "bottom": int(row["top"]) + int(row["height"]),
                          "conf": float(row["conf"])})
        return words, elapsed
    finally:
        for name in os.listdir(tmpdir):
            os.unlink(os.path.join(tmpdir, name))
        os.rmdir(tmpdir)


def column_lines(words):
    """Words -> per-column lines using the app's line grouping rule (same band, sorted left)."""
    lines = {0: [], 1: []}
    for col in (0, 1):
        col_words = sorted((w for w in words if (((w["left"] + w["right"]) // 2 < GUTTER_X) == (col == 0))), key=lambda w: (w["top"], w["left"]))
        current, line_top, line_bottom = [], None, None
        for w in col_words:
            if line_bottom is None:
                current, line_top, line_bottom = [w], w["top"], w["bottom"]
                continue
            band = (line_bottom - line_top) * SAME_LINE_BAND
            if w["top"] <= line_bottom - band:
                current.append(w)
                line_top, line_bottom = min(line_top, w["top"]), max(line_bottom, w["bottom"])
            else:
                lines[col].append(" ".join(x["text"] for x in sorted(current, key=lambda x: x["left"])))
                current, line_top, line_bottom = [w], w["top"], w["bottom"]
        if current:
            lines[col].append(" ".join(x["text"] for x in sorted(current, key=lambda x: x["left"])))
    return lines


def normalize(s: str) -> str:
    s = unicodedata.normalize("NFC", s).replace("\u200b", "").replace("\u200c", "").replace("\u200d", "")
    return re.sub(r"\s+", " ", s).strip()


def levenshtein(a, b) -> int:
    if not a:
        return len(b)
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb)))
        prev = cur
    return prev[-1]


def score(records, words):
    """Per-line CER/WER: each truth line is matched against its best OCR line in the same column."""
    lines = column_lines(words)
    char_d = char_n = word_d = word_n = 0
    for rec in records:
        ocr_lines = [normalize(l) for l in lines[rec["column"]]]
        for truth_line in rec["lines"]:
            t = normalize(truth_line)
            cands_c = [l.replace(" ", "") for l in ocr_lines]
            cands_w = [l.split() for l in ocr_lines]
            tc, tw = t.replace(" ", ""), t.split()
            char_d += min(levenshtein(tc, c) for c in cands_c) if cands_c else len(tc)
            char_n += len(tc)
            word_d += min(levenshtein(tw, c) for c in cands_w) if cands_w else len(tw)
            word_n += len(tw)
    ocr_text = " ".join(normalize(l) for col in (0, 1) for l in lines[col])
    hits = {k: 0 for k in ("name", "guardian", "holding", "area", "serial")}
    for rec in records:
        for k in hits:
            if normalize(rec[k]) in ocr_text:
                hits[k] += 1
    return {"cer": char_d / max(1, char_n), "wer": word_d / max(1, word_n),
            "field_recall": {k: v / len(records) for k, v in hits.items()}}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--font", required=True)
    ap.add_argument("--tessdata-dir", required=True, help="directory with ben.traineddata/eng.traineddata (the ones shipped in the app)")
    ap.add_argument("--compare-dir", default=None, help="optional second tessdata dir (e.g. tessdata_fast) to compare")
    ap.add_argument("--compare-label", default="tessdata_fast")
    ap.add_argument("--out", required=True)
    ap.add_argument("--seeds", type=int, nargs="*", default=[11, 23, 47])
    args = ap.parse_args()

    variants = ["clean", "scan", "lowres"]
    results = {"engine": subprocess.run(["tesseract", "--version"], capture_output=True, text=True).stdout.splitlines()[0],
               "font": os.path.basename(args.font), "page_px": [PAGE_W, PAGE_H], "font_px": FONT_PX,
               "columns": COLUMNS, "records_per_page": COLUMNS * RECORDS_PER_COLUMN, "languages": "ben+eng",
               "oem": 1, "psm": PSM, "seeds": args.seeds, "metric": "per-line CER/WER after column-aware line grouping; exact normalized substring field recall",
               "models": {}}

    models = {f"ben = {os.path.basename(os.path.abspath(args.tessdata_dir))} dir + eng": args.tessdata_dir}
    if args.compare_dir:
        models[args.compare_label] = args.compare_dir

    for model_label, tdir in models.items():
        runs = []
        for serial_style in ("ascii", "bn"):
            for variant in variants:
                scores, seconds = [], []
                for seed in args.seeds:
                    img, records = render_page(seed, args.font, serial_style)
                    words, elapsed = run_tesseract_tsv(degrade(img, variant), tdir)
                    scores.append(score(records, words))
                    seconds.append(elapsed)
                run = {"serial_style": serial_style, "variant": variant, "pages": len(args.seeds),
                       "cer": round(mean(s["cer"] for s in scores), 4), "wer": round(mean(s["wer"] for s in scores), 4),
                       "field_recall": {k: round(mean(s["field_recall"][k] for s in scores), 3) for k in scores[0]["field_recall"]},
                       "seconds_per_page": round(mean(seconds), 1)}
                runs.append(run)
                print(f"{model_label[:38]:38s} serial={serial_style:5s} {variant:7s} CER={run['cer']:.3f} WER={run['wer']:.3f} "
                      f"name={run['field_recall']['name']:.2f} guardian={run['field_recall']['guardian']:.2f} "
                      f"serial={run['field_recall']['serial']:.2f} {run['seconds_per_page']}s/page", flush=True)
        results["models"][model_label] = runs

    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as f:
        json.dump(results, f, ensure_ascii=False, indent=2)
    print("wrote", args.out)


if __name__ == "__main__":
    main()
