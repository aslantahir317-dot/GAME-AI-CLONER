"""Optional real-time room relay for original multiplayer prototypes.

This in-memory relay is for development/testing. Production deployment must add
identity, authorization, persistent rooms, rate limiting and moderation.
"""
from __future__ import annotations

import json
from collections import defaultdict
from typing import Any
from fastapi import FastAPI, WebSocket, WebSocketDisconnect
from pydantic import BaseModel, Field

try:
    from ai.agents import AgentTeam
    from ai.workbench import generate_code_proposal, review_code_proposal, review_code_proposal
except ModuleNotFoundError:
    import sys
    from pathlib import Path
    sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
    from ai.agents import AgentTeam
    from ai.workbench import generate_code_proposal

app = FastAPI(title="GAME AI CLONER Services", version="0.2.0")
team = AgentTeam()
ROOM_CAPACITY = 20
MAX_MESSAGE_BYTES = 8192
rooms: dict[str, set[WebSocket]] = defaultdict(set)

class PlanRequest(BaseModel):
    goal: str = Field(min_length=3, max_length=500)
    observations: list[str] = Field(default_factory=list, max_length=30)

class CodeProposalRequest(BaseModel):
    task: str = Field(min_length=10, max_length=2000)
    context: list[dict[str, str]] = Field(default_factory=list, max_length=8)

class CodeReviewRequest(BaseModel):
    proposal: dict[str, Any]

@app.get("/health")
def health():
    return {"status": "ok", "service": "GAME AI CLONER", "rooms": len(rooms)}

@app.post("/agents/plan")
def create_plan(request: PlanRequest):
    return team.run(request.goal, request.observations)

@app.post("/agents/codegen")
def generate_code(request: CodeProposalRequest):
    """Generate bounded, reviewable code proposals; never writes or executes files."""
    from fastapi import HTTPException
    try:
        return generate_code_proposal(team.provider, request.task, request.context)
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc))
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))

@app.post("/agents/review")
def review_code(request: CodeReviewRequest):
    """Run an independent advisory review; never applies or executes proposed code."""
    from fastapi import HTTPException
    try:
        return review_code_proposal(team.provider, request.proposal)
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc))
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))

@app.get("/rooms")
def room_status():
    return {"rooms": [{"id": key, "players": len(value)} for key, value in rooms.items() if value]}

async def broadcast(room_id: str, payload: dict[str, Any], sender: WebSocket | None = None):
    message = json.dumps(payload, separators=(",", ":"))
    stale = []
    for peer in tuple(rooms[room_id]):
        if peer is sender:
            continue
        try:
            await peer.send_text(message)
        except Exception:
            stale.append(peer)
    for peer in stale:
        rooms[room_id].discard(peer)

@app.websocket("/ws/rooms/{room_id}")
async def room_socket(websocket: WebSocket, room_id: str):
    room_id = room_id.strip().lower()
    if not room_id or len(room_id) > 32 or not room_id.replace("-", "").isalnum():
        await websocket.close(code=1008, reason="Invalid room id")
        return
    await websocket.accept()
    peers = rooms[room_id]
    if len(peers) >= ROOM_CAPACITY:
        await websocket.close(code=1013, reason="Room is full")
        return
    peers.add(websocket)
    await broadcast(room_id, {"type": "presence", "players": len(peers)})
    try:
        while True:
            raw = await websocket.receive_text()
            if len(raw.encode("utf-8")) > MAX_MESSAGE_BYTES:
                await websocket.close(code=1009, reason="Message too large")
                break
            try:
                payload = json.loads(raw)
            except json.JSONDecodeError:
                await websocket.send_json({"type": "error", "message": "Invalid JSON"})
                continue
            if not isinstance(payload, dict) or payload.get("type") not in {"state", "chat"}:
                await websocket.send_json({"type": "error", "message": "Unsupported message type"})
                continue
            if payload["type"] == "chat":
                text = payload.get("text")
                if not isinstance(text, str) or not text.strip():
                    continue
                outgoing = {"type": "chat", "text": text.strip()[:300]}
            else:
                state = payload.get("state")
                if not isinstance(state, dict):
                    await websocket.send_json({"type": "error", "message": "state must be an object"})
                    continue
                outgoing = {"type": "state", "state": state}
            await broadcast(room_id, outgoing, sender=websocket)
    except WebSocketDisconnect:
        pass
    finally:
        peers.discard(websocket)
        if not peers:
            rooms.pop(room_id, None)
        else:
            await broadcast(room_id, {"type": "presence", "players": len(peers)})
