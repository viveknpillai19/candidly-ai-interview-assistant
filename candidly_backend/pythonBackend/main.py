from fastapi import FastAPI
from pydantic import BaseModel
from typing import List, Dict
from prometheus_fastapi_instrumentator import Instrumentator

app = FastAPI(title="Candidly Python API")
Instrumentator().instrument(app).expose(app, endpoint="/metrics")

@app.get("/health")
def health():
    return {"status": "ok"}

class AnalyzeRequest(BaseModel):
    s3_bucket: str
    s3_key: str
    job_description: str

class AnalyzeResult(BaseModel):
    match_score: float
    extracted_keywords: List[str]
    missing_keywords: List[str]
    notes: Dict[str, str]

@app.post("/resume/analyze", response_model=AnalyzeResult)
def analyze(req: AnalyzeRequest):
    expected = {"java","spring","microservices","docker","postgres","aws"}
    extracted = {"java","spring","docker"}
    missing = sorted(list(expected - extracted))
    score = round(len(extracted & expected)/max(len(expected),1) * 100, 2)
    return AnalyzeResult(
        match_score=score,
        extracted_keywords=sorted(list(extracted)),
        missing_keywords=missing,
        notes={"source":"stub", "s3": f"{req.s3_bucket}/{req.s3_key}"}
    )
