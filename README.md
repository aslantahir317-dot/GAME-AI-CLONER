# GAME AI CLONER

**GAME AI CLONER** is an original, extensible 3D game-platform project for Android. It is not a copy of Roblox and does not include Roblox code, assets, accounts, or services.

## What is included now
- Native Android app using Kotlin, OpenGL ES 2.0 and a touch-controlled 3D scene.
- A small original game-engine foundation: renderer, world model and input handling.
- A modular multi-agent Python prototype (observer, analyst, planner, developer and tester roles).
- Optional FastAPI service for running the agent pipeline.
- GitHub Actions workflow that builds a debug APK and stores it as an artifact.

## Build the Android app
1. Open this repository in GitHub.
2. Select **Actions** and run **Build Android APK**, or push a change to `main`.
3. Open the completed workflow run and download the `game-ai-cloner-debug-apk` artifact.
4. Install the APK on an Android device. Android may ask you to allow installation from the browser or file manager.

The workflow uses JDK 17 and Android Gradle Plugin 8.7.3. The first build downloads Gradle and Android dependencies.

## Run the optional AI service
Python 3.11+ is recommended.

```bash
cd server
python -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
uvicorn app:app --host 127.0.0.1 --port 8000
```

Open `http://127.0.0.1:8000/health`.

## Project layout
- `android/`: Android app and original OpenGL ES demo engine.
- `engine/`: engine design notes and platform-neutral world concepts.
- `ai/`: independent agent roles and orchestration.
- `server/`: optional local FastAPI bridge.
- `.github/workflows/`: automated APK build.

## Important boundaries
- The app does not sign in to Roblox, read passwords, bypass access controls, or extract private game data.
- A user may manually study gameplay they are allowed to access. Any future screen capture must use Android's visible, system-managed permission prompt and may be stopped at any time.
- Build original mechanics, art, names, maps and network services. Do not reuse copyrighted assets or impersonate another platform.
- This is a starter implementation, not a complete multiplayer game platform yet. Accounts, moderation, cloud hosting, publishing and production-grade networking require further development.

## License
See [LICENSE](LICENSE).
