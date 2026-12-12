# GAME AI CLONER

An original Android 3D sandbox and creator-platform foundation. It is not a Roblox source-code or asset copy.

## Android world editor
- OpenGL ES 2.0 3D viewport with touch rotation and a camera that follows the avatar.
- A simple avatar with directional movement, jump and gravity.
- Add cubes, terrain tiles and wall blocks.
- Select the next editable object, move it, resize it, or delete it.
- Save and restore the scene locally on the device using versioned JSON.
- Lightweight native Kotlin implementation; no paid AI API key is required for the local agent prototype.

## Multi-agent development team
The local orchestrator coordinates specialist roles:
- Observer and analyst — normalize user-provided observations and extract requirements.
- Planner — split the goal into work items with explicit dependencies and acceptance checks.
- Engine, physics and world-builder — separate implementation workstreams.
- Multiplayer and social — protocol, identity and privacy design workstreams.
- Creator-platform and safety — publishing, discovery, moderation and reporting requirements.
- QA, reviewer and tester — dependency review and a checklist of acceptance tests.

POST /agents/plan returns the team roster, analysis, work items, specialist briefs, dependency review and test checklist. Work items are marked queued and checks not_run until a real implementation/test runner completes them.

**Honest capability note:** these built-in agents are deterministic local role workers, not 13 independent frontier AI models. The interfaces are separated so real model providers can be connected later. The observer accepts only notes deliberately supplied by the user; it does not secretly inspect other apps or collect account credentials.

## Optional server
Install server/requirements.txt, then run from the repository root:

    uvicorn server.app:app --host 0.0.0.0 --port 8000

- GET /health — health status
- POST /agents/plan — multi-agent planning and review
- GET /rooms — in-memory room status
- /ws/rooms/{room_id} — bounded WebSocket relay for state/chat messages

The WebSocket relay is a development foundation only. It is in-memory and unauthenticated; do not expose it publicly as a production multiplayer service. Production requires authenticated identities, authorization, server-authoritative simulation, persistence, rate limiting, moderation, abuse reporting and secure deployment.

## Build
GitHub Actions builds a debug APK on pushes to main. Download the artifact from the repository Actions page.

## Still under development
This is not yet a complete Roblox-scale service. Missing major systems include real model-provider connections and execution workers, secure accounts, a production authoritative multiplayer simulation, friend/social systems, moderation and reporting workflows, creator publishing, asset import/marketplace, a visual scripting sandbox, and consent-based screen observation with a visible stop control. These are not claimed as implemented.
