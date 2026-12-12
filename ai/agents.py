"""Small deterministic multi-agent prototype; no external API keys required."""
from dataclasses import dataclass, asdict
from typing import Any

@dataclass
class Task:
    goal: str
    observations: list[str]
    plan: list[str]
    files_to_build: list[str]
    tests: list[str]

class ObserverAgent:
    name = "observer"
    def run(self, notes: list[str]) -> list[str]:
        # Accept only notes the user deliberately supplies.
        return [n.strip()[:500] for n in notes if isinstance(n, str) and n.strip()][:30]

class AnalystAgent:
    name = "analyst"
    def run(self, goal: str, observations: list[str]) -> dict[str, Any]:
        return {"goal": goal[:500], "features": observations, "assumptions": [
            "Only user-provided or explicitly authorized observations are considered.",
            "Unknown behavior must be verified rather than guessed."
        ]}

class PlannerAgent:
    name = "planner"
    def run(self, analysis: dict[str, Any]) -> list[str]:
        return [
            "Define an original, small playable prototype.",
            "Implement the world and controls in isolated engine modules.",
            "Add tests for the core interaction.",
            "Review permissions, privacy and asset licensing."
        ]

class DeveloperAgent:
    name = "developer"
    def run(self, plan: list[str]) -> list[str]:
        return ["Create a scoped implementation task for: " + item for item in plan]

class TesterAgent:
    name = "tester"
    def run(self, tasks: list[str]) -> list[str]:
        return ["Pending: " + task for task in tasks]

class AgentTeam:
    def run(self, goal: str, notes: list[str] | None = None) -> dict[str, Any]:
        observations = ObserverAgent().run(notes or [])
        analysis = AnalystAgent().run(goal, observations)
        plan = PlannerAgent().run(analysis)
        tasks = DeveloperAgent().run(plan)
        checks = TesterAgent().run(tasks)
        return {"analysis": analysis, "plan": plan, "developer_tasks": tasks, "tests": checks}

if __name__ == "__main__":
    import json
    print(json.dumps(AgentTeam().run("Build an original 3D sandbox game", []), ensure_ascii=False, indent=2))
