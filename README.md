# GAME AI CLONER

An original Android 3D sandbox and creator-platform foundation. It is not a Roblox source-code or asset copy.

## Android world editor
- OpenGL ES 2.0 3D viewport with touch rotation and a camera that follows the avatar.
- A simple avatar with directional movement, jump and gravity.
- Add cubes, terrain tiles and wall blocks.
- Select the next editable object, move it, resize it, or delete it.
- Save and restore the scene locally on the device using versioned JSON.
- Lightweight native Kotlin implementation. The model team runs on the server, not inside the APK.

## Multi-agent development team
The local orchestrator coordinates specialist roles:
- Observer and analyst — normalize user-provided observations and extract requirements.
- Planner — split the goal into work items with explicit dependencies and acceptance checks.
- Engine, physics and world-builder — separate implementation workstreams.
- Multiplayer and social — protocol, identity and privacy design workstreams.
- Creator-platform and safety — publishing, discovery, moderation and reporting requirements.
- QA, reviewer and tester — dependency review and a checklist of acceptance tests.

POST /agents/plan returns the team roster, analysis, work items, specialist briefs, dependency review and test checklist. With a model provider configured, each specialist can generate a technical proposal; without one, deterministic role briefs are returned. Checks remain not_run until a real test runner completes them.

### Connect real model agents (optional)
Set these environment variables on the server deployment (never in the Android app or Git repository):

    MODEL_BASE_URL=https://your-openai-compatible-provider/v1
    MODEL_NAME=your-model-name
    MODEL_API_KEY=your-secret-key

The adapter uses the OpenAI-compatible /chat/completions endpoint. The eight specialist roles make separate model requests. Provider limits and charges depend on the chosen provider; free, unlimited model access is not guaranteed. Keys are not returned by the API. A provider failure is reported per specialist and does not mark work complete.

**Honest capability note:** the team has 13 named roles and can call a configured model separately for each of its eight specialist workstreams. These are role-separated requests to the configured model, not eight different model companies or autonomous coding agents. They generate proposals only; they do not edit files, execute code, or commit changes. The observer accepts only notes deliberately supplied by the user; it does not secretly inspect other apps or collect account credentials.

## Optional server
Install server/requirements.txt, then run from the repository root:

    uvicorn server.app:app --host 0.0.0.0 --port 8000

- GET /health — health status
- POST /agents/plan — multi-agent planning and review
- GET /rooms — in-memory room status
- /ws/rooms/{room_id} — bounded WebSocket relay for state/chat messages

The WebSocket relay is a development foundation only. It is in-memory and unauthenticated; do not expose it publicly as a production multiplayer service. Production requires authenticated identities, authorization, server-authoritative simulation, persistence, rate limiting, moderation, abuse reporting and secure deployment.

## GamePass account retention and deployment storage
GamePass records are linked to the user's account, not the installed APK. Reinstalling the app will not remove membership while the user signs into the same account. The $50 plan is annual and remains active through its verified expiry date; renewal is required to continue after that date.

The SQLite database must live on durable storage in production. Set `GAME_DB_PATH` to a file path on the hosting provider's persistent disk (for example, `/var/data/game_data.sqlite3` only when that disk is actually mounted). If the host uses an ephemeral filesystem, account and membership records can be lost on redeploy/restart. Back up the database. The Google Play Billing client and server verification endpoint are implemented on the `feature/google-play-gamepass` branch. Purchases remain disabled until the Play Console subscription product, service-account credentials and durable database storage are configured. See `docs/GOOGLE_PLAY_GAMEPASS.md`; do not collect payments before completing the release checks.

## Build
GitHub Actions builds a debug APK on pushes to main. Download the artifact from the repository Actions page.

## Still under development
This is not yet a complete Roblox-scale service. Missing major systems include autonomous code-writing/execution workers, secure accounts, a production authoritative multiplayer simulation, friend/social systems, moderation and reporting workflows, creator publishing, asset import/marketplace, a visual scripting sandbox, and consent-based screen observation with a visible stop control. These are not claimed as implemented.


### Guarded AI coding workbench

The server exposes `POST /agents/codegen` for model-backed code proposals.
Request JSON:

    {
      "task": "Add a simple scene validation helper",
      "context": [
        {"path": "ai/example.py", "content": "existing source text"}
      ]
    }

The model must return structured JSON containing a summary, proposed complete
file contents, and suggested tests. The server enforces a small file-count and
size limit and permits proposals only under `ai/`, `server/`, `engine/`,
and `docs/`. The response is marked `awaiting_human_review`. It does not
write files, execute generated code, run shell commands, or commit changes.
Review and test every proposal before manually applying it. The endpoint
requires the optional model provider environment variables described above.


A separate POST /agents/review endpoint accepts a proposal and makes a
second, independent model request to inspect correctness, maintainability and
security. It returns an advisory approve, revise or reject verdict with
issues, security concerns and suggested tests. The review does not apply code
or execute tests; human review remains required.
