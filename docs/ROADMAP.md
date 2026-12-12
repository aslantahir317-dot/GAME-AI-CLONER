# Roadmap

## Milestone 1 — foundation
- [x] Native Android project structure
- [x] OpenGL ES scene and touch rotation
- [x] Modular multi-agent planning prototype
- [x] Optional local API
- [x] Automated debug APK workflow

## Milestone 2 — world editor foundation
- [x] Scene/entity data model with stable IDs
- [x] Move, resize and remove scene objects in the engine model
- [x] Versioned JSON scene serialization and validated loading
- [x] Wire the world model into the OpenGL renderer
- [x] Native editor controls to add, move, resize and delete objects
- [x] Highlight the currently selected object
- [x] Save and load a world locally on Android
- [x] Cycle the selected object by tapping the 3D viewport
- [x] Basic button-driven player movement, jump, gravity and follow camera (collision-aware controller remains open)

## Milestone 3 — creator tools
- [x] Basic terrain tiles, cubes and wall-block placement (advanced mesh tools remain open)
- [ ] Visual world editor with object properties
- [ ] Original asset import pipeline
- [ ] Scripted game rules in a restricted sandbox
- [ ] Automated gameplay tests

## Milestone 4 — online platform
- [x] Prototype username/password accounts, hashed passwords and bearer sessions (production privacy and account recovery remain open)
- [ ] Authoritative multiplayer server with room lifecycle
- [x] Friend requests, acceptance and friend lists (parties and moderated chat remain open)
- [ ] Reporting, blocking, parental safety and moderation tools
- [ ] Creator publishing and versioned game storage

## Milestone 5 — authorized observation and AI collaboration
- [x] Separate observer, analyst, planner, developer and tester agent roles
- [x] Deterministic local agent pipeline and unit tests
- [ ] Android MediaProjection consent flow
- [ ] Visible recording indicator and immediate stop control
- [ ] User-reviewed notes; no password or private-data collection
- [ ] Transform observations into original mechanics, never copied assets

## Current limitations
This build is a 3D world-editor foundation. It is not yet a full Roblox-scale platform: there is no player controller, online multiplayer, creator publishing, asset marketplace or production moderation system.
