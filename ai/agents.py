"""Role-based multi-agent orchestration for an original game platform.

The built-in agents are deterministic local workers. Each role has a narrow
contract so external model providers can be plugged in later without changing
the orchestration API. No game account credentials or private assets are read.
"""
from __future__ import annotations

from dataclasses import asdict, dataclass
from typing import Any

try:
    from ai.providers import ModelProvider
except ModuleNotFoundError:
    from providers import ModelProvider


@dataclass
class WorkItem:
    id: str
    agent: str
    objective: str
    deliverable: str
    depends_on: list[str]
    acceptance_checks: list[str]


class ObserverAgent:
    name = "observer"

    def run(self, notes: list[str] | None) -> list[str]:
        """Normalize only notes deliberately supplied by the user."""
        clean: list[str] = []
        for note in notes or []:
            if isinstance(note, str) and note.strip():
                clean.append(note.strip()[:500])
            if len(clean) == 30:
                break
        return clean


class AnalystAgent:
    name = "analyst"

    def run(self, goal: str, observations: list[str]) -> dict[str, Any]:
        return {
            "goal": goal.strip()[:500],
            "features": observations,
            "constraints": [
                "Build original code, mechanics and assets; do not copy proprietary source or private assets.",
                "Use only user-provided or explicitly authorized observations.",
                "Treat unknown behavior as an open question and verify it.",
                "Keep Android memory and storage usage suitable for modest devices."
            ],
            "assumptions": [
                "The first target is a small, playable creator-platform prototype.",
                "Production accounts, multiplayer and moderation require dedicated security review."
            ],
        }


class PlannerAgent:
    name = "planner"

    def run(self, analysis: dict[str, Any]) -> list[WorkItem]:
        # Independent workstreams can proceed in parallel; integration waits
        # until the core engine and contracts exist.
        return [
            WorkItem("W01", "engine", "Create the original 3D runtime foundation",
                     "Engine module, scene lifecycle and frame loop", [],
                     ["Scene loads without crashing", "Frame loop remains responsive"]),
            WorkItem("W02", "physics", "Implement predictable player and object physics",
                     "Movement, gravity, collision and jump rules", ["W01"],
                     ["Player cannot pass through solid test geometry", "Movement is frame-rate independent"]),
            WorkItem("W03", "world-builder", "Build creator tools for original worlds",
                     "Place, select, transform and save world objects", ["W01"],
                     ["World edits persist after reload", "Invalid scene data is rejected"]),
            WorkItem("W04", "multiplayer", "Specify a secure multiplayer protocol",
                     "Message schema and server-authoritative simulation design", ["W01", "W02"],
                     ["Messages are size-limited and validated", "Clients cannot authoritatively set trusted state"]),
            WorkItem("W05", "social", "Design player identity and social foundations",
                     "Account, profile, friend and privacy requirements", [],
                     ["No plaintext passwords", "Privacy and age-safety requirements documented"]),
            WorkItem("W06", "creator-platform", "Design publishing and discovery",
                     "Experience metadata, versioning and publishing workflow", ["W03"],
                     ["Creator owns publication rights", "Published versions can be moderated"]),
            WorkItem("W07", "safety", "Define platform safety controls",
                     "Reporting, moderation queues and abuse response requirements", ["W05", "W06"],
                     ["Report flow is documented", "Enforcement actions are auditable"]),
            WorkItem("W08", "qa", "Verify integration and regression behavior",
                     "Automated test suite and integration report", ["W02", "W03", "W04"],
                     ["Core tests pass", "Known limitations are reported"]),
        ]


class SpecialistAgent:
    """Local specialist that turns a work item into a concrete engineering brief."""

    def __init__(self, name: str, provider: ModelProvider | None = None):
        self.name = name
        self.provider = provider

    def run(self, item: WorkItem, goal: str) -> dict[str, Any]:
        brief = {"work_id": item.id, "agent": self.name, "objective": item.objective,
                 "deliverable": item.deliverable, "depends_on": item.depends_on,
                 "acceptance_checks": item.acceptance_checks}
        if self.provider is None:
            return {**brief, "status": "queued", "notice": "No model provider configured; role brief only."}
        prompt = ("You are the " + self.name + " specialist building an original 3D creator platform. "
                  "Do not copy proprietary code, branding or private assets. Return architecture, modules, "
                  "ordered steps, edge cases and tests. Do not claim code changed or tests ran. Never request credentials.\n"
                  + "Goal: " + goal[:500] + "\nTask: " + str(brief))
        try:
            proposal = self.provider.generate("Be a careful senior game-engine engineer. Be specific and honest.", prompt)
            return {**brief, "status": "model_generated", "proposal": proposal}
        except RuntimeError:
            return {**brief, "status": "provider_error", "notice": "Model unavailable; no work executed."}


class ReviewerAgent:
    name = "reviewer"

    def run(self, briefs: list[dict[str, Any]]) -> dict[str, Any]:
        ids = {brief["work_id"] for brief in briefs}
        missing = [
            dependency
            for brief in briefs
            for dependency in brief["depends_on"]
            if dependency not in ids
        ]
        duplicate_ids = len(ids) != len(briefs)
        return {
            "approved": not missing and not duplicate_ids,
            "missing_dependencies": sorted(set(missing)),
            "duplicate_work_ids": duplicate_ids,
            "review_notes": [
                "Specialist work is separated by responsibility.",
                "Integration and security-sensitive work is gated by dependencies.",
                "Queued means assigned, not completed or tested."
            ],
        }


class TesterAgent:
    name = "tester"

    def run(self, briefs: list[dict[str, Any]]) -> list[dict[str, str]]:
        return [
            {
                "work_id": brief["work_id"],
                "check": check,
                "status": "not_run",
            }
            for brief in briefs
            for check in brief["acceptance_checks"]
        ]


class AgentTeam:
    """Coordinates specialist roles and returns a stable JSON-friendly report."""

    def __init__(self) -> None:
        self.observer = ObserverAgent()
        self.analyst = AnalystAgent()
        self.planner = PlannerAgent()
        self.reviewer = ReviewerAgent()
        self.tester = TesterAgent()
        self.provider = ModelProvider.from_env()

    def run(self, goal: str, notes: list[str] | None = None) -> dict[str, Any]:
        if not isinstance(goal, str) or len(goal.strip()) < 3:
            raise ValueError("goal must contain at least 3 characters")
        observations = self.observer.run(notes)
        analysis = self.analyst.run(goal, observations)
        work_items = self.planner.run(analysis)
        briefs = [
            SpecialistAgent(item.agent, self.provider).run(item, goal)
            for item in work_items
        ]
        review = self.reviewer.run(briefs)
        checks = self.tester.run(briefs)
        return {
            "team": [
                "observer", "analyst", "planner", "engine", "physics",
                "world-builder", "multiplayer", "social", "creator-platform",
                "safety", "qa", "reviewer", "tester"
            ],
            "analysis": analysis,
            "work_items": [asdict(item) for item in work_items],
            "specialist_briefs": briefs,
            "review": review,
            "tests": checks,
            "execution_status": ("model_assisted_planning" if any(b["status"] == "model_generated" for b in briefs) else "planned"),
            "model_provider_configured": self.provider is not None,
            "notice": "Model proposals are not code changes. Code execution and commits remain disabled.",
        }


if __name__ == "__main__":
    import json
    print(json.dumps(
        AgentTeam().run("Build an original 3D creator platform"),
        ensure_ascii=False,
        indent=2,
    ))
