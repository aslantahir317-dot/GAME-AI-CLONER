from pathlib import Path
import sys

from fastapi import FastAPI
from pydantic import BaseModel, Field

try:
    from ai.agents import AgentTeam
except ModuleNotFoundError:
    # Also support launching with the server directory as the working directory.
    sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
    from ai.agents import AgentTeam

app = FastAPI(title="GAME AI CLONER Agent Service", version="0.1.0")
team = AgentTeam()

class PlanRequest(BaseModel):
    goal: str = Field(min_length=3, max_length=500)
    observations: list[str] = Field(default_factory=list, max_length=30)

@app.get("/health")
def health():
    return {"status": "ok", "service": "GAME AI CLONER agents"}

@app.post("/agents/plan")
def create_plan(request: PlanRequest):
    return team.run(request.goal, request.observations)
