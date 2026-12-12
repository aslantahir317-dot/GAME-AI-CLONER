# Optional agent, account and multiplayer prototype API

Install dependencies from the repository root:

```bash
python -m pip install -r server/requirements.txt
uvicorn server.app:app --host 127.0.0.1 --port 8000
```

## Account and social endpoints

- `POST /accounts/register` — create a username and password; returns a bearer session.
- `POST /accounts/login` — authenticate and create a new session.
- `POST /accounts/logout` — revoke the current session.
- `GET /me` — return the authenticated player's basic account identity.
- `POST /friends/{username}/request` — send a friend request (an incoming request is accepted automatically if the recipient sends one back).
- `GET /friends/requests` — list incoming friend requests.
- `POST /friends/{username}/accept` — accept an incoming request.
- `GET /friends` — list accepted friends.

Account endpoints use `Authorization: Bearer <access_token>`. Passwords are salted and hashed with PBKDF2-HMAC-SHA256; session tokens are stored as SHA-256 hashes and expire after seven days. SQLite data is stored at `server/game_data.sqlite3` by default. Set `GAME_DB_PATH` to choose another location. Usernames are public identifiers; do not use real names or sensitive personal information.

## AI and multiplayer endpoints

- `GET /health`
- `POST /agents/plan` — deterministic local multi-agent planning pipeline.
- `POST /agents/codegen` — generate bounded code proposals for human review; does not write or execute files.
- `POST /agents/review` — advisory review of a proposal; does not apply code or execute tests.
- `GET /rooms` — in-memory room occupancy.
- `/ws/rooms/{room_id}` — WebSocket relay for JSON `state` and `chat` messages.

Example WebSocket messages:

```json
{"type":"state","state":{"x":1,"y":0,"z":2}}
{"type":"chat","text":"Hello"}
```

Room capacity is capped at 20 peers and incoming messages at 8 KiB. Rooms disappear when empty. The WebSocket relay is still an unauthenticated development prototype and must not be exposed as production multiplayer. The account database and friend endpoints are prototype foundations, not a production identity service. Production deployment needs HTTPS/WSS, login throttling, email/account recovery design, moderation, privacy controls, backups, monitoring, secret management and an independent security review.
