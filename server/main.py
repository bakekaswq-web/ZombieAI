import base64
import json
import os
import sqlite3
from datetime import datetime, timezone
from pathlib import Path
from typing import Literal

import httpx
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field

APP_DIR = Path(__file__).resolve().parent
DB_PATH = Path(os.getenv("ZOMBIEAI_DB", str(APP_DIR / "zombieai_memory.sqlite3")))
OPENAI_API_KEY = os.getenv("OPENAI_API_KEY", "").strip()
OPENAI_MODEL = os.getenv("OPENAI_MODEL", "").strip()
OPENAI_BASE_URL = os.getenv("OPENAI_BASE_URL", "https://api.openai.com/v1").rstrip("/")

app = FastAPI(title="Zombie AI Vision Server", version="2.0.0")

class Frame(BaseModel):
    index: int = 0
    image_base64: str = Field(min_length=20, max_length=12_000_000)

class AnalyzeRequest(BaseModel):
    source: Literal["live", "video"] = "live"
    frames: list[Frame] = Field(min_length=1, max_length=8)

class FeedbackRequest(BaseModel):
    analysis_id: int
    outcome: Literal["good", "bad", "unknown"]
    note: str = Field(default="", max_length=1000)


def db():
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    return conn


@app.on_event("startup")
def startup():
    with db() as conn:
        conn.execute("""CREATE TABLE IF NOT EXISTS analyses (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            created_at TEXT NOT NULL,
            source TEXT NOT NULL,
            model TEXT NOT NULL,
            result_json TEXT NOT NULL,
            outcome TEXT NOT NULL DEFAULT 'unknown',
            feedback_note TEXT NOT NULL DEFAULT ''
        )""")


@app.get("/health")
def health():
    return {"ok": True, "service": "zombie-ai-vision", "model_configured": bool(OPENAI_API_KEY and OPENAI_MODEL)}


def extract_output_text(response: dict) -> str:
    chunks = []
    for item in response.get("output", []):
        if item.get("type") == "message":
            for part in item.get("content", []):
                if part.get("type") == "output_text":
                    chunks.append(part.get("text", ""))
    return "\n".join(chunks).strip()


def parse_model_json(text: str) -> dict:
    cleaned = text.strip()
    if cleaned.startswith("```"):
        cleaned = cleaned.split("\n", 1)[-1].rsplit("```", 1)[0].strip()
    start, end = cleaned.find("{"), cleaned.rfind("}")
    if start < 0 or end <= start:
        raise ValueError("Model did not return a JSON object")
    return json.loads(cleaned[start:end + 1])


@app.post("/analyze/frames")
async def analyze_frames(request: AnalyzeRequest):
    if not OPENAI_API_KEY or not OPENAI_MODEL:
        raise HTTPException(503, "서버 관리자가 OPENAI_API_KEY와 OPENAI_MODEL을 설정해야 합니다.")

    content = [{
        "type": "input_text",
        "text": (
            "Analyze these screenshots from the mobile game Zombie High School. "
            "Do not assume unknown details. If role/map cannot be identified, use unknown. "
            "Distinguish visible evidence from guesses. Return ONLY valid JSON with keys: "
            "summary (string, Korean), player_role (human|zombie|common|unknown), "
            "map_name (string or unknown), visible_elements (array of short Korean strings), "
            "suggested_decisions (array of concise, non-executing, non-combat suggestions in Korean, "
            "such as route awareness, objective priority, teammate support, or avoiding danger), "
            "confidence (number 0 to 1), uncertainties (array of Korean strings). "
            "Possible game elements include players, switches, prison, exits, objectives, and UI indicators. "
            "Do not invent positions or game state that are not visible. For multiple frames, "
            "describe only changes that can be established from the sequence."
        )
    }]
    for frame in request.frames:
        try:
            raw = base64.b64decode(frame.image_base64, validate=True)
        except Exception:
            raise HTTPException(400, "잘못된 이미지 데이터입니다.")
        if len(raw) > 8 * 1024 * 1024:
            raise HTTPException(413, "이미지 한 장의 크기는 8MB 이하여야 합니다.")
        data_url = "data:image/jpeg;base64," + base64.b64encode(raw).decode("ascii")
        content.append({"type": "input_text", "text": f"Frame {frame.index + 1}"})
        content.append({"type": "input_image", "image_url": data_url, "detail": "high"})

    payload = {
        "model": OPENAI_MODEL,
        "input": [{"role": "user", "content": content}],
        "max_output_tokens": 900,
        "store": False
    }
    headers = {"Authorization": f"Bearer {OPENAI_API_KEY}", "Content-Type": "application/json"}
    try:
        async with httpx.AsyncClient(timeout=100.0) as client:
            response = await client.post(f"{OPENAI_BASE_URL}/responses", headers=headers, json=payload)
    except httpx.HTTPError as exc:
        raise HTTPException(502, f"AI 제공자 연결 실패: {type(exc).__name__}")
    if response.status_code >= 400:
        # Do not return provider response headers or secrets to the app.
        raise HTTPException(502, f"AI 제공자 오류 ({response.status_code}). 서버 로그에서 설정을 확인하세요.")
    try:
        model_response = response.json()
        result = parse_model_json(extract_output_text(model_response))
    except Exception:
        raise HTTPException(502, "AI 응답을 구조화하지 못했습니다. 다시 시도해 주세요.")

    role = result.get("player_role", "unknown")
    if role not in {"human", "zombie", "common", "unknown"}:
        role = "unknown"
    result["player_role"] = role
    result["summary"] = str(result.get("summary", "화면 분석 완료"))[:1200]
    result["map_name"] = str(result.get("map_name", "unknown"))[:120]
    result["visible_elements"] = [str(x)[:100] for x in result.get("visible_elements", [])[:20]]
    result["suggested_decisions"] = [str(x)[:240] for x in result.get("suggested_decisions", [])[:10]]
    result["uncertainties"] = [str(x)[:200] for x in result.get("uncertainties", [])[:10]]
    try:
        result["confidence"] = max(0.0, min(1.0, float(result.get("confidence", 0.0))))
    except (TypeError, ValueError):
        result["confidence"] = 0.0

    with db() as conn:
        cur = conn.execute(
            "INSERT INTO analyses(created_at, source, model, result_json) VALUES(?,?,?,?)",
            (datetime.now(timezone.utc).isoformat(), request.source, OPENAI_MODEL, json.dumps(result, ensure_ascii=False))
        )
        result["analysis_id"] = cur.lastrowid
    return result


@app.post("/memory/feedback")
def save_feedback(request: FeedbackRequest):
    with db() as conn:
        cur = conn.execute(
            "UPDATE analyses SET outcome=?, feedback_note=? WHERE id=?",
            (request.outcome, request.note.strip(), request.analysis_id)
        )
        if cur.rowcount == 0:
            raise HTTPException(404, "분석 기록을 찾을 수 없습니다.")
    return {"saved": True, "analysis_id": request.analysis_id}


@app.get("/memory/summary")
def memory_summary():
    with db() as conn:
        total = conn.execute("SELECT COUNT(*) FROM analyses").fetchone()[0]
        good = conn.execute("SELECT COUNT(*) FROM analyses WHERE outcome='good'").fetchone()[0]
        bad = conn.execute("SELECT COUNT(*) FROM analyses WHERE outcome='bad'").fetchone()[0]
        recent = conn.execute("SELECT id, created_at, source, outcome FROM analyses ORDER BY id DESC LIMIT 10").fetchall()
    return {"total_analyses": total, "good_feedback": good, "bad_feedback": bad, "recent": [dict(x) for x in recent]}
