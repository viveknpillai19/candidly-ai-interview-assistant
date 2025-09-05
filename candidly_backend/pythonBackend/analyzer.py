import io
import os
import re
import time
from typing import Dict, List, Tuple

import boto3
import pdfplumber
from docx import Document
from loguru import logger

S3_ENDPOINT = os.getenv("S3_ENDPOINT", "http://minio:9000")
S3_ACCESS_KEY = os.getenv("S3_ACCESS_KEY")
S3_SECRET_KEY = os.getenv("S3_SECRET_KEY")
S3_BUCKET_DEFAULT = os.getenv("S3_BUCKET", "candidly")

# --- S3 helpers ---

def _s3_client():
    return boto3.client(
        "s3",
        endpoint_url=S3_ENDPOINT,
        aws_access_key_id=S3_ACCESS_KEY,
        aws_secret_access_key=S3_SECRET_KEY,
    )

def fetch_object(bucket: str, key: str) -> bytes:
    """Download object bytes from S3/MinIO."""
    logger.info(f"Downloading s3://{bucket}/{key}")
    s3 = _s3_client()
    resp = s3.get_object(Bucket=bucket, Key=key)
    data = resp["Body"].read()
    logger.info(f"Downloaded {len(data)} bytes")
    return data

# --- Text extraction ---

def extract_text_from_pdf(data: bytes) -> str:
    text_chunks: List[str] = []
    with pdfplumber.open(io.BytesIO(data)) as pdf:
        for page in pdf.pages:
            text = page.extract_text() or ""
            text_chunks.append(text)
    return "\n".join(text_chunks)

def extract_text_from_docx(data: bytes) -> str:
    f = io.BytesIO(data)
    doc = Document(f)
    return "\n".join(p.text for p in doc.paragraphs)

def extract_text_auto(data: bytes, key_or_name: str) -> Tuple[str, str]:
    """Return (text, format) by file extension."""
    ext = key_or_name.lower().rsplit(".", 1)[-1] if "." in key_or_name else ""
    if ext in ("pdf",):
        return extract_text_from_pdf(data), "pdf"
    if ext in ("docx",):
        return extract_text_from_docx(data), "docx"
    # fallback: try PDF first, then DOCX
    try:
        return extract_text_from_pdf(data), "pdf?"
    except Exception:
        try:
            return extract_text_from_docx(data), "docx?"
        except Exception:
            return "", "unknown"

# --- Simple analysis ---

_WORD_RE = re.compile(r"[A-Za-z0-9+#\.]{2,}")  # keep tokens like c#, c++, .net, etc.

def tokenize(text: str) -> List[str]:
    return [m.group(0).lower() for m in _WORD_RE.finditer(text)]

def keyword_diff(resume_text: str, jd_text: str):
    r_tokens = set(tokenize(resume_text))
    j_tokens = set(tokenize(jd_text))

    # naive “keywords” = the tokens in JD that look like skills/tech
    # tweak: keep tokens with digits/special or length>=3 to avoid stopword noise
    def looks_like_keyword(tok: str) -> bool:
        return bool(re.search(r"[\d#\.+-]", tok)) or len(tok) >= 3

    jd_keywords = {t for t in j_tokens if looks_like_keyword(t)}
    extracted = sorted(list(jd_keywords & r_tokens))
    missing = sorted(list(jd_keywords - r_tokens))
    # simple score = coverage of JD keywords that appear in resume
    score = 0.0
    if jd_keywords:
        score = round(len(extracted) / len(jd_keywords) * 100.0, 2)

    return {
        "match_score": score,
        "extracted_keywords": extracted,
        "missing_keywords": missing,
        "counts": {
            "resume_tokens": len(r_tokens),
            "jd_keywords": len(jd_keywords),
        },
    }

def analyze_resume(bucket: str, key: str, job_description: str) -> Dict:
    """
    Download resume from S3, extract text (PDF/DOCX), diff vs JD, return structured analysis.
    """
    t0 = time.time()
    raw = fetch_object(bucket, key)
    text, fmt = extract_text_auto(raw, key)
    extract_ms = int((time.time() - t0) * 1000)

    if not text.strip():
        logger.warning("No text extracted from the resume")
        return {
            "match_score": 0.0,
            "extracted_keywords": [],
            "missing_keywords": [],
            "notes": {
                "format": fmt,
                "warning": "Could not extract text; is the file a scanned image?",
                "s3": f"{bucket}/{key}",
                "extract_ms": extract_ms,
            },
        }

    result = keyword_diff(text, job_description)
    result["notes"] = {
        "format": fmt,
        "s3": f"{bucket}/{key}",
        "extract_ms": extract_ms,
    }
    return result
