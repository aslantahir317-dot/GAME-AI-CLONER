import unittest
from agents import AgentTeam, ObserverAgent

class AgentTeamTests(unittest.TestCase):
    def test_observer_limits_and_normalizes_notes(self):
        notes = ObserverAgent().run(["  jump  ", "", "x" * 900, 12])
        self.assertEqual(notes[0], "jump")
        self.assertEqual(len(notes[1]), 500)
        self.assertEqual(len(notes), 2)

    def test_pipeline_returns_all_roles(self):
        result = AgentTeam().run("Build a small original 3D world", ["players can jump"])
        self.assertIn("analysis", result)
        self.assertTrue(result["plan"])
        self.assertTrue(result["developer_tasks"])
        self.assertTrue(result["tests"])
        self.assertEqual(result["analysis"]["features"], ["players can jump"])

if __name__ == "__main__":
    unittest.main()
