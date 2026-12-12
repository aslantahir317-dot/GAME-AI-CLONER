# Optional agent and multiplayer relay API

Install dependencies from the repository root:

```bash
python -m pip install -r server/requirements.txt
uvicorn server.app:app --host 127.0.0.1 --port 8000
```

Endpoints:
- `GET /health`
- `POST /agents/plan` — deterministic local multi-agent pipeline
- `GET /rooms` — in-memory room occupancy
- `/ws/rooms/{room_id}` — WebSocket relay for JSON `state` and `chat` messages

Example WebSocket messages:
```json
{"type":"state","state":{"x":1,"y":0,"z":2}}
{"type":"chat","text":"Hello"}
```

Room capacity is capped at 20 peers and incoming messages at 8 KiB. Rooms disappear when empty. This is a development relay, not production multiplayer: it has no accounts, authentication, persistence, authoritative physics, anti-cheat, moderation, or encryption configuration. Deploy only behind a properly secured HTTPS/WSS reverse proxy after those controls are implemented.
