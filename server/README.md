# Optional agent API

Run from the repository root after installing `server/requirements.txt`:

```bash
uvicorn server.app:app --host 127.0.0.1 --port 8000
```

The `POST /agents/plan` endpoint accepts a goal and optional short, user-provided observation notes. This starter pipeline is deterministic and does not call paid AI APIs.
