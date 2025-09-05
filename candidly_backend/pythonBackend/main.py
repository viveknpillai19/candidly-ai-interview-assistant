from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field
from typing import List, Dict
from loguru import logger

from prometheus_fastapi_instrumentator import Instrumentator
from prometheus_client import Counter, Histogram

from analyzer import analyze_resume

app = FastAPI(title="Candidly Python API")

# Prometheus default instrumentation
Instrumentator().instrument(app).expose(app, endpoint="/metrics")

# Custom metrics
REQS = Counter("resume_analyze_requests_total", "Total analyze requests")
FAILS = Counter("resume_analyze_failures_total", "Total analyze failures")
DUR = Histogram("resume_analyze_duration_seconds", "Analyze duration (sec)")

@app.get("/health")
def health():
    return {"status": "ok"}

class AnalyzeRequest(BaseModel):
    s3_bucket: str = Field(..., description="S3/MinIO bucket name")
    s3_key: str = Field(..., description="Object key within the bucket")
    job_description: str = Field(..., min_length=5, description="Plain text JD")

class AnalyzeResult(BaseModel):
    match_score: float
    extracted_keywords: List[str]
    missing_keywords: List[str]
    notes: Dict[str, str]

@app.post("/resume/analyze", response_model=AnalyzeResult)
def analyze(req: AnalyzeRequest):
    REQS.inc()
    with DUR.time():
        try:
            result = analyze_resume(req.s3_bucket, req.s3_key, req.job_description)
            # ensure schema has required fields even on warning path
            return AnalyzeResult(
                match_score=float(result.get("match_score", 0.0)),
                extracted_keywords=list(result.get("extracted_keywords", [])),
                missing_keywords=list(result.get("missing_keywords", [])),
                notes={k: str(v) for k, v in result.get("notes", {}).items()},
            )
        except Exception as e:
            logger.exception("Analyze failed")
            FAILS.inc()
            raise HTTPException(status_code=500, detail="Analyze failed")
