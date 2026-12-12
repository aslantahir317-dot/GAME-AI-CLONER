"""HTTP and WebSocket integration tests for the service."""
import os
import tempfile
import unittest
from unittest.mock import patch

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
        self.temp_dir = tempfile.TemporaryDirectory()
        self.env = patch.dict(os.environ, {"GAME_DB_PATH": os.path.join(self.temp_dir.name, "test.sqlite3")})
        self.env.start()
        self.client = TestClient(app)
        self.original_provider = team.provider

    def tearDown(self):
        team.provider = self.original_provider
        self.env.stop()
        self.temp_dir.cleanup()

    def register(self, username):
        return self.client.post("/accounts/register", json={
            "username": username, "password": "correct-horse-42"
        })

    def test_gamepass_status_is_account_scoped_and_not_sellable_yet(self):
        account = self.register("PassBuyer").json()
        headers = {"Authorization": f"Bearer {account['access_token']}"}
        response = self.client.get("/gamepass/status", headers=headers)
        self.assertEqual(response.status_code, 200)
        data = response.json()
        self.assertEqual(data["price_usd"], 50)
        self.assertEqual(data["billing_period"], "year")
        self.assertFalse(data["active"])
        self.assertFalse(data["purchase_enabled"])
        self.assertTrue(data["account_bound"])
        self.assertTrue(data["retained_on_same_account"])
        self.assertTrue(data["billing_period_requires_renewal"])

    def test_health_endpoint(self):
        response = self.client.get("/health")
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["status"], "ok")

    def test_plan_endpoint_returns_workstreams(self):
        response = self.client.post("/agents/plan", json={"goal": "Build an original 3D sandbox"})
        self.assertEqual(response.status_code, 200)
        self.assertIn("team", response.json())
        self.assertIn("work_items", response.json())

    def test_register_login_me_and_logout(self):
        registered = self.register("Builder_01")
        self.assertEqual(registered.status_code, 201)
        token = registered.json()["access_token"]
        headers = {"Authorization": f"Bearer {token}"}
        me = self.client.get("/me", headers=headers)
        self.assertEqual(me.status_code, 200)
        self.assertEqual(me.json()["user"]["username"], "Builder_01")
        logged_out = self.client.post("/accounts/logout", headers=headers)
        self.assertEqual(logged_out.status_code, 200)
        self.assertEqual(self.client.get("/me", headers=headers).status_code, 401)

    def test_login_rejects_wrong_password_and_duplicate_username(self):
        self.assertEqual(self.register("Builder_02").status_code, 201)
        duplicate = self.register("builder_02")
        self.assertEqual(duplicate.status_code, 409)
        wrong = self.client.post("/accounts/login", json={
            "username": "Builder_02", "password": "wrong-password"
        })
        self.assertEqual(wrong.status_code, 401)

    def test_account_requires_authenticated_session(self):
        self.assertEqual(self.client.get("/me").status_code, 401)

    def test_friend_request_and_acceptance(self):
        first = self.register("Builder_A").json()
        second = self.register("Builder_B").json()
        a = {"Authorization": f"Bearer {first['access_token']}"}
        b = {"Authorization": f"Bearer {second['access_token']}"}
        sent = self.client.post("/friends/Builder_B/request", headers=a)
        self.assertEqual(sent.status_code, 201)
        pending = self.client.get("/friends/requests", headers=b)
        self.assertEqual(pending.json()["requests"][0]["username"], "Builder_A")
        accepted = self.client.post("/friends/Builder_A/accept", headers=b)
        self.assertEqual(accepted.status_code, 200)
        self.assertEqual(self.client.get("/friends", headers=a).json()["friends"], ["Builder_B"])

    def test_cannot_send_friend_request_to_self(self):
        user = self.register("Builder_C").json()
        headers = {"Authorization": f"Bearer {user['access_token']}"}
        response = self.client.post("/friends/Builder_C/request", headers=headers)
        self.assertEqual(response.status_code, 400)

    def test_game_publish_discovery_and_detail(self):
        account = self.register("WorldMaker").json()
        headers = {"Authorization": f"Bearer {account['access_token']}"}
        scene = {"version": 1, "objects": [{"type": "cube", "position": [0, 0, 0]}]}
        published = self.client.post("/games", headers=headers, json={
            "title": "My Tiny World", "description": "A test world", "scene": scene
        })
        self.assertEqual(published.status_code, 201)
        game_id = published.json()["id"]
        listing = self.client.get("/games")
        self.assertEqual(listing.status_code, 200)
        self.assertEqual(listing.json()["games"][0]["title"], "My Tiny World")
        detail = self.client.get(f"/games/{game_id}")
        self.assertEqual(detail.status_code, 200)
        self.assertEqual(detail.json()["scene"], scene)

    def test_game_publish_requires_login_and_rejects_oversized_scene(self):
        payload = {"title": "A World", "description": "", "scene": {"objects": []}}
        self.assertEqual(self.client.post("/games", json=payload).status_code, 401)
        account = self.register("WorldMaker2").json()
        headers = {"Authorization": f"Bearer {account['access_token']}"}
        oversized = {"title": "Large World", "description": "", "scene": {"blob": "x" * 100_001}}
        self.assertEqual(self.client.post("/games", headers=headers, json=oversized).status_code, 413)

    def test_codegen_requires_provider(self):
        team.provider = None
        response = self.client.post("/agents/codegen", json={"task": "Create a safe scene helper"})
        self.assertEqual(response.status_code, 503)

    def test_codegen_returns_reviewable_proposal(self):
        team.provider = FakeProvider()
        response = self.client.post("/agents/codegen", json={"task": "Create a safe scene helper"})
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["status"], "awaiting_human_review")
        self.assertFalse(response.json()["applied"])

    def test_review_endpoint_returns_advisory_verdict(self):
        team.provider = FakeProvider()
        response = self.client.post("/agents/review", json={
            "proposal": {"files": [{"path": "ai/example.py", "content": "VALUE = 1"}]}
        })
        self.assertEqual(response.status_code, 200)
        self.assertEqual(response.json()["verdict"], "approve")
        self.assertFalse(response.json()["applied"])
        self.assertFalse(response.json()["tests_executed"])

    def test_websocket_room_presence_and_chat_requires_accounts(self):
        first_token = self.register("RoomPlayerA").json()["access_token"]
        second_token = self.register("RoomPlayerB").json()["access_token"]
        first_headers = {"Authorization": f"Bearer {first_token}"}
        second_headers = {"Authorization": f"Bearer {second_token}"}
        with self.client.websocket_connect("/ws/rooms/test-room", headers=first_headers) as first:
            with self.client.websocket_connect("/ws/rooms/test-room", headers=second_headers) as second:
                first_presence = first.receive_json()
                second_presence = first.receive_json()
                self.assertEqual(first_presence["type"], "presence")
                self.assertEqual(first_presence["players"], 1)
                self.assertEqual(second_presence["type"], "presence")
                self.assertEqual(second_presence["players"], 2)
                second.send_json({"type": "chat", "text": "Hello room"})
                self.assertEqual(first.receive_json(), {"type": "chat", "text": "Hello room"})

    def test_websocket_rejects_missing_or_invalid_session(self):
        for headers in ({}, {"Authorization": "Bearer " + "x" * 40}):
            with self.assertRaises(Exception):
                with self.client.websocket_connect("/ws/rooms/private-room", headers=headers):
                    pass

    def test_websocket_rejects_invalid_room_id(self):
        token = self.register("RoomPlayerC").json()["access_token"]
        headers = {"Authorization": f"Bearer {token}"}
        with self.assertRaises(Exception):
            with self.client.websocket_connect("/ws/rooms/invalid%20room", headers=headers):
                pass

    def test_review_rejects_unsafe_path(self):
        team.provider = FakeProvider()
        response = self.client.post("/agents/review", json={
            "proposal": {"files": [{"path": "../../outside.py", "content": "x"}]}
        })
        self.assertEqual(response.status_code, 422)


if __name__ == "__main__":
    unittest.main()
