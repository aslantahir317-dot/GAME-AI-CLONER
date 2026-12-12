import unittest

from agents import AgentTeam, ObserverAgent, ReviewerAgent
from workbench import validate_file_proposals, generate_code_proposal, review_code_proposal


class AgentTeamTests(unittest.TestCase):
    def test_observer_limits_and_normalizes_notes(self):
        notes = ObserverAgent().run(["  jump  ", "", "x" * 900, 12])
        self.assertEqual(notes[0], "jump")
        self.assertEqual(len(notes[1]), 500)
        self.assertEqual(len(notes), 2)

    def test_pipeline_assigns_specialists_and_dependencies(self):
        result = AgentTeam().run(
            "Build a small original 3D world",
            ["players can jump"],
        )
        self.assertIn("analysis", result)
        self.assertEqual(result["analysis"]["features"], ["players can jump"])
        self.assertGreaterEqual(len(result["team"]), 10)
        self.assertEqual(result["execution_status"], "planned")
        self.assertTrue(result["review"]["approved"])
        self.assertGreaterEqual(len(result["specialist_briefs"]), 8)
        self.assertTrue(all(t["status"] == "queued" for t in result["specialist_briefs"]))

    def test_review_detects_missing_dependencies(self):
        reviewer = ReviewerAgent()
        report = reviewer.run([
            {"work_id": "W2", "depends_on": ["W1"]}
        ])
        self.assertFalse(report["approved"])
        self.assertEqual(report["missing_dependencies"], ["W1"])

    def test_invalid_goal_is_rejected(self):
        with self.assertRaises(ValueError):
            AgentTeam().run("  ")

    def test_workbench_accepts_safe_file_proposals(self):
        result = validate_file_proposals({
            "summary": "Add a module",
            "files": [{"path": "ai/example.py", "content": "VALUE = 1\\n"}],
            "tests": ["Import the module"],
        })
        self.assertEqual(result["status"], "awaiting_human_review")
        self.assertFalse(result["applied"])

    def test_workbench_rejects_traversal_and_secret_paths(self):
        for path in ("../../outside.py", "ai/../outside.py", "server/.env", "android/app.py"):
            with self.subTest(path=path):
                with self.assertRaises(ValueError):
                    validate_file_proposals({"files": [{"path": path, "content": "x"}]})

    def test_workbench_rejects_duplicate_and_oversized_files(self):
        with self.assertRaises(ValueError):
            validate_file_proposals({"files": [
                {"path": "ai/a.py", "content": "1"},
                {"path": "ai/a.py", "content": "2"},
            ]})
        with self.assertRaises(ValueError):
            validate_file_proposals({"files": [
                {"path": "ai/a.py", "content": "x" * 18001}
            ]})

    def test_codegen_requires_configured_provider(self):
        with self.assertRaises(RuntimeError):
            generate_code_proposal(None, "Create a safe module", [])


    def test_independent_reviewer_returns_advisory_report(self):
        class FakeProvider:
            def generate(self, system_prompt, user_prompt):
                return '{"verdict":"revise","summary":"Add input checks","issues":["Missing validation"],"security_concerns":[],"suggested_tests":["Test empty input"]}'
        proposal = {"files": [{"path": "ai/example.py", "content": "VALUE = 1"}]}
        report = review_code_proposal(FakeProvider(), proposal)
        self.assertEqual(report["verdict"], "revise")
        self.assertFalse(report["applied"])
        self.assertFalse(report["tests_executed"])
        self.assertEqual(report["issues"], ["Missing validation"])

    def test_reviewer_rejects_invalid_verdict(self):
        class FakeProvider:
            def generate(self, system_prompt, user_prompt):
                return '{"verdict":"ship_it","summary":"ok"}'
        with self.assertRaises(ValueError):
            review_code_proposal(FakeProvider(), {
                "files": [{"path": "ai/example.py", "content": "x"}]
            })

    def test_reviewer_requires_provider(self):
        with self.assertRaises(RuntimeError):
            review_code_proposal(None, {
                "files": [{"path": "ai/example.py", "content": "x"}]
            })

if __name__ == "__main__":
    unittest.main()
