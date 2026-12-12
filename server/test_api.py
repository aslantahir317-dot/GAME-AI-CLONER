"""HTTP-level tests for the FastAPI service endpoints."""
import unittest
from fastapi.testclient import TestClient

from server.app import app, team


class FakeProvider:
    def generate(self, system_prompt, user_prompt):
        if "Review this proposed change" in user_prompt:
            return (
                '{"verdict":"approve","summary":"Looks sound",'
                '"issues":[],"security_concerns":[],"suggested_tests":["Run unit tests"]}'
            )
        return (
            '{"summary":"Add a tiny helper","files":['
            '{"path":"ai/example.py","content":"VALUE = 1\\n"}],'
            '"tests":["Import the helper"]}'
        )


class ServiceApiTests(unittest.TestCase):
    def setUp(self):
        self.client = TestClient(app)
        self.original_provider = team.provider

    def tearDown(self):
        team.provider = self.original_provider

    def test_health_endpoint(self):
        response = self.client.get("/health")
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["status"], "ok")

    def test_plan_endpoint_returns_workstreams(self):
        response = self.client.post(
            "/agents/plan",
            json={"goal": "Build an original 3D sandbox"},
        )
        self.assertEqual(response.status_code, 200)
        self.assertIn("team", response.json())
        self.assertIn("work_items", response.json())

    def test_codegen_requires_provider(self):
        team.provider = None
        response = self.client.post(
            "/agents/codegen",
            json={"task": "Create a safe scene helper"},
        )
        self.assertEqual(response.status_code, 503)

    def test_codegen_returns_reviewable_proposal(self):
        team.provider = FakeProvider()
        response = self.client.post(
            "/agents/codegen",
            json={"task": "Create a safe scene helper"},
        )
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["status"], "awaiting_human_review")
        self.assertFalse(response.json()["applied"])

    def test_review_endpoint_returns_advisory_verdict(self):
        team.provider = FakeProvider()
        response = self.client.post(
            "/agents/review",
            json={"proposal": {
                "files": [{"path": "ai/example.py", "content": "VALUE = 1"}]
            }},
        )
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["verdict"], "approve")
        self.assertFalse(response.json()["applied"])
        self.assertFalse(response.json()["tests_executed"])


    def test_websocket_room_presence_and_chat(self):
        with self.client.websocket_connect("/ws/rooms/test-room") as first:
            with self.client.websocket_connect("/ws/rooms/test-room") as second:
                first_presence = first.receive_json()
                second_presence = first.receive_json()
                self.assertEqual(first_presence["type"], "presence")
                self.assertEqual(first_presence["players"], 1)
                self.assertEqual(second_presence["type"], "presence")
                self.assertEqual(second_presence["players"], 2)
                second.send_json({"type": "chat", "text": "Hello room"})
                message = first.receive_json()
                self.assertEqual(message, {"type": "chat", "text": "Hello room"})

    def test_websocket_rejects_invalid_room_id(self):
        with self.assertRaises(Exception):
            with self.client.websocket_connect("/ws/rooms/invalid%20room"):
                pass

    def test_review_rejects_unsafe_path(self):
        team.provider = FakeProvider()
        response = self.client.post(
            "/agents/review",
            json={"proposal": {
                "files": [{"path": "../../outside.py", "content": "x"}]
            }},
        )
        self.assertEqual(response.status_code, 422)


if __name__ == "__main__":
    unittest.main()
