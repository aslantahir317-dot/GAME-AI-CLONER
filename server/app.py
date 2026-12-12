"""Development API for an original creator platform.

The SQLite account layer is a prototype foundation. Production deployment still
needs HTTPS, secret management, abuse controls, backups and a security review.
"""
from __future__ import annotations

import hashlib
import json
import os
import re
import secrets
import sqlite3
import time
from datetime import datetime, timezone
from contextlib import contextmanager
from collections import defaultdict
from pathlib import Path
from typing import Any

from fastapi import Depends, FastAPI, Header, HTTPException, WebSocket, WebSocketDisconnect
from pydantic import BaseModel, Field

try:
    from ai.agents import AgentTeam
    from ai.workbench import generate_code_proposal, review_code_proposal
except ModuleNotFoundError:
    import sys
    sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
    from ai.agents import AgentTeam
    from ai.workbench import generate_code_proposal, review_code_proposal

app = FastAPI(title="GAME AI CLONER Services", version="0.3.0")
team = AgentTeam()
ROOM_CAPACITY = 20
MAX_MESSAGE_BYTES = 8192
SESSION_TTL_SECONDS = 60 * 60 * 24 * 7
PBKDF2_ITERATIONS = 210_000
USERNAME_RE = re.compile(r"^[a-zA-Z0-9_]{3,20}$")
rooms: dict[str, set[WebSocket]] = defaultdict(set)


def database_path() -> str:
    path = os.environ.get("GAME_DB_PATH", str(Path(__file__).with_name("game_data.sqlite3")))
    if path != ":memory:":
        Path(path).parent.mkdir(parents=True, exist_ok=True)
    return path


@contextmanager
def connect_db():
    db = sqlite3.connect(database_path(), timeout=10)
    db.row_factory = sqlite3.Row
    db.execute("PRAGMA foreign_keys = ON")
    db.executescript("""
        CREATE TABLE IF NOT EXISTS users (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            username TEXT NOT NULL UNIQUE COLLATE NOCASE,
            password_salt BLOB NOT NULL,
            password_hash BLOB NOT NULL,
            created_at INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS sessions (
            token_hash TEXT PRIMARY KEY,
            user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            expires_at INTEGER NOT NULL
        );
        CREATE TABLE IF NOT EXISTS friend_requests (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            sender_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            receiver_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            created_at INTEGER NOT NULL,
            UNIQUE(sender_id, receiver_id),
            CHECK(sender_id != receiver_id)
        );
        CREATE TABLE IF NOT EXISTS friendships (
            user_low INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            user_high INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            created_at INTEGER NOT NULL,
            PRIMARY KEY(user_low, user_high),
            CHECK(user_low < user_high)
        );
        CREATE TABLE IF NOT EXISTS gamepass_subscriptions (
            user_id INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
            expires_at INTEGER NOT NULL,
            source TEXT NOT NULL DEFAULT 'manual',
            transaction_id TEXT UNIQUE
        );
        CREATE TABLE IF NOT EXISTS published_games (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            owner_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
            title TEXT NOT NULL,
            description TEXT NOT NULL,
            scene_json TEXT NOT NULL,
            created_at INTEGER NOT NULL
        );
    """)
    try:
        yield db
    finally:
        db.close()


def password_digest(password: str, salt: bytes) -> bytes:
    return hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, PBKDF2_ITERATIONS)


def issue_session(db: sqlite3.Connection, user_id: int) -> str:
    token = secrets.token_urlsafe(32)
    token_hash = hashlib.sha256(token.encode("ascii")).hexdigest()
    now = int(time.time())
    db.execute("DELETE FROM sessions WHERE expires_at <= ?", (now,))
    db.execute(
        "INSERT INTO sessions(token_hash,user_id,expires_at) VALUES(?,?,?)",
        (token_hash, user_id, now + SESSION_TTL_SECONDS),
    )
    db.commit()
    return token


def user_from_token(token: str) -> dict[str, Any] | None:
    if len(token) < 30 or len(token) > 200:
        return None
    token_hash = hashlib.sha256(token.encode("utf-8")).hexdigest()
    with connect_db() as db:
        row = db.execute(
            """SELECT users.id, users.username FROM sessions
               JOIN users ON users.id = sessions.user_id
               WHERE sessions.token_hash = ? AND sessions.expires_at > ?""",
            (token_hash, int(time.time())),
        ).fetchone()
    if row is None:
        return None
    return {"id": row["id"], "username": row["username"]}


def user_from_token(token: str) -> dict[str, Any] | None:
    if len(token) < 30 or len(token) > 200:
        return None
    token_hash = hashlib.sha256(token.encode("utf-8")).hexdigest()
    with connect_db() as db:
        row = db.execute(
            """SELECT users.id, users.username FROM sessions
               JOIN users ON users.id = sessions.user_id
               WHERE sessions.token_hash = ? AND sessions.expires_at > ?""",
            (token_hash, int(time.time())),
        ).fetchone()
    if row is None:
        return None
    return {"id": row["id"], "username": row["username"]}


def current_user(authorization: str | None = Header(default=None)) -> dict[str, Any]:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Bearer session required")
    user = user_from_token(authorization[7:].strip())
    if user is None:
        raise HTTPException(status_code=401, detail="Session expired or invalid")
    return user

class PlanRequest(BaseModel):
    goal: str = Field(min_length=3, max_length=500)
    observations: list[str] = Field(default_factory=list, max_length=30)


class CodeProposalRequest(BaseModel):
    task: str = Field(min_length=10, max_length=2000)
    context: list[dict[str, str]] = Field(default_factory=list, max_length=8)


class CodeReviewRequest(BaseModel):
    proposal: dict[str, Any]


class RegisterRequest(BaseModel):
    username: str = Field(min_length=3, max_length=20, pattern=r"^[a-zA-Z0-9_]+$")
    password: str = Field(min_length=10, max_length=128)


class LoginRequest(BaseModel):
    username: str = Field(min_length=3, max_length=20)
    password: str = Field(min_length=1, max_length=128)


class GamePublishRequest(BaseModel):
    title: str = Field(min_length=3, max_length=40)
    description: str = Field(default="", max_length=240)
    scene: dict[str, Any]


class FriendRequestBody(BaseModel):
    pass


class GamePassVerifyRequest(BaseModel):
    purchase_token: str = Field(min_length=20, max_length=4096)


@app.get("/health")
def health():
    return {"status": "ok", "service": "GAME AI CLONER", "rooms": len(rooms)}


@app.post("/accounts/register", status_code=201)
def register(request: RegisterRequest):
    if not USERNAME_RE.fullmatch(request.username):
        raise HTTPException(status_code=422, detail="Username must be 3-20 letters, numbers or underscores")
    salt = secrets.token_bytes(16)
    digest = password_digest(request.password, salt)
    try:
        with connect_db() as db:
            cursor = db.execute(
                "INSERT INTO users(username,password_salt,password_hash,created_at) VALUES(?,?,?,?)",
                (request.username, salt, digest, int(time.time())),
            )
            user_id = cursor.lastrowid
            token = issue_session(db, user_id)
    except sqlite3.IntegrityError:
        raise HTTPException(status_code=409, detail="Username is unavailable")
    return {"user": {"id": user_id, "username": request.username}, "access_token": token, "token_type": "bearer"}


@app.post("/accounts/login")
def login(request: LoginRequest):
    with connect_db() as db:
        row = db.execute(
            "SELECT id,username,password_salt,password_hash FROM users WHERE username = ? COLLATE NOCASE",
            (request.username,),
        ).fetchone()
        if row is None:
            raise HTTPException(status_code=401, detail="Invalid username or password")
        candidate = password_digest(request.password, row["password_salt"])
        if not secrets.compare_digest(candidate, row["password_hash"]):
            raise HTTPException(status_code=401, detail="Invalid username or password")
        token = issue_session(db, row["id"])
    return {"user": {"id": row["id"], "username": row["username"]}, "access_token": token, "token_type": "bearer"}


@app.post("/accounts/logout")
def logout(user: dict[str, Any] = Depends(current_user), authorization: str | None = Header(default=None)):
    token = authorization[7:].strip()
    token_hash = hashlib.sha256(token.encode("utf-8")).hexdigest()
    with connect_db() as db:
        db.execute("DELETE FROM sessions WHERE token_hash = ?", (token_hash,))
        db.commit()
    return {"status": "logged_out"}


@app.get("/me")
def me(user: dict[str, Any] = Depends(current_user)):
    return {"user": user}


def google_play_subscription(purchase_token: str, username: str) -> dict[str, Any]:
    """Fetch the subscription directly from Google Play; never trust client purchase claims."""
    package_name = os.environ.get("GOOGLE_PLAY_PACKAGE_NAME", "").strip()
    product_id = os.environ.get("GOOGLE_PLAY_GAMEPASS_PRODUCT_ID", "").strip()
    credentials_path = os.environ.get("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON", "").strip()
    if not package_name or not product_id or not credentials_path or not Path(credentials_path).is_file():
        raise HTTPException(status_code=503, detail="Google Play verification is not configured")
    try:
        from google.oauth2 import service_account
        from googleapiclient.discovery import build
        credentials = service_account.Credentials.from_service_account_file(
            credentials_path,
            scopes=["https://www.googleapis.com/auth/androidpublisher"],
        )
        publisher = build("androidpublisher", "v3", credentials=credentials, cache_discovery=False)
        result = publisher.purchases().subscriptionsv2().get(
            packageName=package_name, token=purchase_token
        ).execute()
    except Exception:
        raise HTTPException(status_code=502, detail="Google Play purchase verification failed")
    external_ids = result.get("externalAccountIdentifiers") or {}
    expected_account_id = hashlib.sha256(username.lower().encode("utf-8")).hexdigest()
    if external_ids.get("obfuscatedExternalAccountId") != expected_account_id:
        raise HTTPException(status_code=403, detail="Purchase is not linked to this game account")
    line_items = result.get("lineItems", [])
    matching = next((item for item in line_items if item.get("productId") == product_id), None)
    state = result.get("subscriptionState", "")
    if matching is None or state not in {
        "SUBSCRIPTION_STATE_ACTIVE",
        "SUBSCRIPTION_STATE_IN_GRACE_PERIOD",
        "SUBSCRIPTION_STATE_CANCELED",
    }:
        raise HTTPException(status_code=402, detail="No active GamePass subscription was found")
    expiry_text = matching.get("expiryTime")
    if not expiry_text:
        raise HTTPException(status_code=402, detail="Google Play did not return a valid expiry date")
    try:
        expiry = datetime.fromisoformat(expiry_text.replace("Z", "+00:00"))
        expires_at = int(expiry.astimezone(timezone.utc).timestamp())
    except (TypeError, ValueError):
        raise HTTPException(status_code=502, detail="Invalid subscription expiry returned by Google Play")
    if expires_at <= int(time.time()):
        raise HTTPException(status_code=402, detail="GamePass subscription has expired")
    return {
        "expires_at": expires_at,
        "product_id": product_id,
        "state": state,
        "acknowledgement_state": result.get("acknowledgementState", ""),
    }


def acknowledge_google_play_subscription(purchase_token: str, product_id: str) -> None:
    package_name = os.environ["GOOGLE_PLAY_PACKAGE_NAME"].strip()
    credentials_path = os.environ["GOOGLE_PLAY_SERVICE_ACCOUNT_JSON"].strip()
    from google.oauth2 import service_account
    from googleapiclient.discovery import build
    credentials = service_account.Credentials.from_service_account_file(
        credentials_path,
        scopes=["https://www.googleapis.com/auth/androidpublisher"],
    )
    publisher = build("androidpublisher", "v3", credentials=credentials, cache_discovery=False)
    publisher.purchases().subscriptions().acknowledge(
        packageName=package_name,
        subscriptionId=product_id,
        token=purchase_token,
        body={},
    ).execute()


@app.post("/gamepass/verify")
def verify_gamepass_purchase(
    request: GamePassVerifyRequest,
    user: dict[str, Any] = Depends(current_user),
):
    verified = google_play_subscription(request.purchase_token, user["username"])
    try:
        with connect_db() as db:
            existing = db.execute(
                "SELECT user_id FROM gamepass_subscriptions WHERE transaction_id = ?",
                (request.purchase_token,),
            ).fetchone()
            if existing is not None and existing["user_id"] != user["id"]:
                raise HTTPException(status_code=409, detail="This purchase is already linked to another account")
            db.execute(
                """INSERT INTO gamepass_subscriptions(user_id,expires_at,source,transaction_id)
                   VALUES(?,?,?,?)
                   ON CONFLICT(user_id) DO UPDATE SET
                     expires_at=excluded.expires_at,
                     source=excluded.source,
                     transaction_id=excluded.transaction_id""",
                (user["id"], verified["expires_at"], "google_play", request.purchase_token),
            )
            db.commit()
    except sqlite3.IntegrityError:
        raise HTTPException(status_code=409, detail="This purchase is already linked to another account")
    if verified["acknowledgement_state"] != "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED":
        try:
            acknowledge_google_play_subscription(request.purchase_token, verified["product_id"])
        except Exception:
            raise HTTPException(status_code=502, detail="Purchase verified but Google Play acknowledgement needs retry")
    return {
        "status": "verified",
        "product": "GamePass",
        "active": True,
        "expires_at": verified["expires_at"],
        "source": "google_play",
    }


@app.get("/gamepass/status")
def gamepass_status(user: dict[str, Any] = Depends(current_user)):
    """Return account-bound membership status and refresh Google Play subscription expiry."""
    now = int(time.time())
    with connect_db() as db:
        row = db.execute(
            "SELECT expires_at FROM gamepass_subscriptions WHERE user_id = ?",
            (user["id"],),
        ).fetchone()
    expires_at = int(row["expires_at"]) if row else None
    if row:
        with connect_db() as db:
            source_row = db.execute(
                "SELECT source,transaction_id FROM gamepass_subscriptions WHERE user_id = ?",
                (user["id"],),
            ).fetchone()
        if source_row and source_row["source"] == "google_play" and source_row["transaction_id"]:
            try:
                latest = google_play_subscription(source_row["transaction_id"], user["username"])
                expires_at = latest["expires_at"]
                with connect_db() as db:
                    db.execute(
                        "UPDATE gamepass_subscriptions SET expires_at = ? WHERE user_id = ?",
                        (expires_at, user["id"]),
                    )
                    db.commit()
            except HTTPException as exc:
                if exc.status_code == 402:
                    expires_at = now
                    with connect_db() as db:
                        db.execute(
                            "UPDATE gamepass_subscriptions SET expires_at = ? WHERE user_id = ?",
                            (expires_at, user["id"]),
                        )
                        db.commit()
                else:
                    raise
    active = expires_at is not None and expires_at > now
    return {
        "product": "GamePass",
        "price_usd": 50,
        "billing_period": "year",
        "active": active,
        "expires_at": expires_at if active else None,
        "purchase_enabled": bool(os.environ.get("GOOGLE_PLAY_PACKAGE_NAME") and os.environ.get("GOOGLE_PLAY_GAMEPASS_PRODUCT_ID") and os.environ.get("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON") and Path(os.environ.get("GOOGLE_PLAY_SERVICE_ACCOUNT_JSON", "")).is_file()),
        "account_bound": True,
        "retained_on_same_account": True,
        "billing_period_requires_renewal": True,
        "message": "Purchases are enabled only when Google Play package, product ID and service-account verification are configured.",
    }


@app.post("/friends/{username}/request", status_code=201)
def send_friend_request(username: str, user: dict[str, Any] = Depends(current_user)):
    with connect_db() as db:
        target = db.execute("SELECT id,username FROM users WHERE username = ? COLLATE NOCASE", (username,)).fetchone()
        if target is None:
            raise HTTPException(status_code=404, detail="Player not found")
        if target["id"] == user["id"]:
            raise HTTPException(status_code=400, detail="You cannot friend yourself")
        low, high = sorted((user["id"], target["id"]))
        if db.execute("SELECT 1 FROM friendships WHERE user_low=? AND user_high=?", (low, high)).fetchone():
            raise HTTPException(status_code=409, detail="Already friends")
        existing = db.execute(
            "SELECT sender_id,receiver_id FROM friend_requests WHERE (sender_id=? AND receiver_id=?) OR (sender_id=? AND receiver_id=?)",
            (user["id"], target["id"], target["id"], user["id"]),
        ).fetchone()
        if existing:
            if existing["sender_id"] == target["id"] and existing["receiver_id"] == user["id"]:
                db.execute("DELETE FROM friend_requests WHERE id IN (SELECT id FROM friend_requests WHERE sender_id=? AND receiver_id=?)",
                           (target["id"], user["id"]))
                db.execute("INSERT INTO friendships(user_low,user_high,created_at) VALUES(?,?,?)",
                           (low, high, int(time.time())))
                db.commit()
                return {"status": "friends", "username": target["username"]}
            raise HTTPException(status_code=409, detail="Friend request already pending")
        db.execute("INSERT INTO friend_requests(sender_id,receiver_id,created_at) VALUES(?,?,?)",
                   (user["id"], target["id"], int(time.time())))
        db.commit()
    return {"status": "request_sent", "username": target["username"]}


@app.get("/friends/requests")
def list_friend_requests(user: dict[str, Any] = Depends(current_user)):
    with connect_db() as db:
        rows = db.execute(
            """SELECT users.username, friend_requests.created_at
               FROM friend_requests JOIN users ON users.id=friend_requests.sender_id
               WHERE friend_requests.receiver_id=? ORDER BY friend_requests.created_at""",
            (user["id"],),
        ).fetchall()
    return {"requests": [{"username": row["username"], "created_at": row["created_at"]} for row in rows]}


@app.post("/friends/{username}/accept")
def accept_friend_request(username: str, user: dict[str, Any] = Depends(current_user)):
    with connect_db() as db:
        sender = db.execute("SELECT id,username FROM users WHERE username=? COLLATE NOCASE", (username,)).fetchone()
        if sender is None:
            raise HTTPException(status_code=404, detail="Player not found")
        cursor = db.execute(
            "DELETE FROM friend_requests WHERE sender_id=? AND receiver_id=?",
            (sender["id"], user["id"]),
        )
        if cursor.rowcount == 0:
            raise HTTPException(status_code=404, detail="Friend request not found")
        low, high = sorted((sender["id"], user["id"]))
        db.execute("INSERT OR IGNORE INTO friendships(user_low,user_high,created_at) VALUES(?,?,?)",
                   (low, high, int(time.time())))
        db.commit()
    return {"status": "friends", "username": sender["username"]}


@app.get("/friends")
def list_friends(user: dict[str, Any] = Depends(current_user)):
    with connect_db() as db:
        rows = db.execute(
            """SELECT users.username FROM friendships
               JOIN users ON users.id = CASE
                 WHEN friendships.user_low=? THEN friendships.user_high
                 ELSE friendships.user_low END
               WHERE friendships.user_low=? OR friendships.user_high=?
               ORDER BY users.username COLLATE NOCASE""",
            (user["id"], user["id"], user["id"]),
        ).fetchall()
    return {"friends": [row["username"] for row in rows]}


@app.post("/games", status_code=201)
def publish_game(request: GamePublishRequest, user: dict[str, Any] = Depends(current_user)):
    scene_json = json.dumps(request.scene, separators=(",", ":"), ensure_ascii=False)
    if len(scene_json.encode("utf-8")) > 100_000:
        raise HTTPException(status_code=413, detail="Scene data exceeds 100 KB")
    now = int(time.time())
    with connect_db() as db:
        cursor = db.execute(
            "INSERT INTO published_games(owner_id,title,description,scene_json,created_at) VALUES(?,?,?,?,?)",
            (user["id"], request.title.strip(), request.description.strip(), scene_json, now),
        )
        game_id = cursor.lastrowid
        db.commit()
    return {"id": game_id, "title": request.title.strip(), "owner": user["username"], "created_at": now}


@app.get("/games")
def list_published_games():
    with connect_db() as db:
        rows = db.execute(
            """SELECT published_games.id, published_games.title, published_games.description,
                      published_games.created_at, users.username AS owner
               FROM published_games JOIN users ON users.id=published_games.owner_id
               ORDER BY published_games.created_at DESC LIMIT 100"""
        ).fetchall()
    return {"games": [
        {"id": row["id"], "title": row["title"], "description": row["description"],
         "owner": row["owner"], "created_at": row["created_at"]}
        for row in rows
    ]}


@app.get("/games/{game_id}")
def get_published_game(game_id: int):
    with connect_db() as db:
        row = db.execute(
            """SELECT published_games.id, published_games.title, published_games.description,
                      published_games.scene_json, published_games.created_at, users.username AS owner
               FROM published_games JOIN users ON users.id=published_games.owner_id
               WHERE published_games.id=?""",
            (game_id,),
        ).fetchone()
    if row is None:
        raise HTTPException(status_code=404, detail="Game not found")
    return {"id": row["id"], "title": row["title"], "description": row["description"],
            "scene": json.loads(row["scene_json"]), "owner": row["owner"], "created_at": row["created_at"]}


@app.post("/agents/plan")
def create_plan(request: PlanRequest):
    return team.run(request.goal, request.observations)


@app.post("/agents/codegen")
def generate_code(request: CodeProposalRequest):
    try:
        return generate_code_proposal(team.provider, request.task, request.context)
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc))
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))


@app.post("/agents/review")
def review_code(request: CodeReviewRequest):
    try:
        return review_code_proposal(team.provider, request.proposal)
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc))
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))


@app.get("/rooms")
def room_status():
    return {"rooms": [{"id": key, "players": len(value)} for key, value in rooms.items() if value]}


async def broadcast(room_id: str, payload: dict[str, Any], sender: WebSocket | None = None):
    message = json.dumps(payload, separators=(",", ":"))
    stale = []
    for peer in tuple(rooms[room_id]):
        if peer is sender:
            continue
        try:
            await peer.send_text(message)
        except Exception:
            stale.append(peer)
    for peer in stale:
        rooms[room_id].discard(peer)


@app.websocket("/ws/rooms/{room_id}")
async def room_socket(websocket: WebSocket, room_id: str):
    room_id = room_id.strip().lower()
    if not room_id or len(room_id) > 32 or not room_id.replace("-", "").isalnum():
        await websocket.close(code=1008, reason="Invalid room id")
        return
    authorization = websocket.headers.get("authorization", "")
    room_user = user_from_token(authorization[7:].strip()) if authorization.startswith("Bearer ") else None
    if room_user is None:
        await websocket.close(code=1008, reason="Valid account session required")
        return

    await websocket.accept()
    peers = rooms[room_id]
    if len(peers) >= ROOM_CAPACITY:
        await websocket.close(code=1013, reason="Room is full")
        return
    peers.add(websocket)
    await broadcast(room_id, {"type": "presence", "players": len(peers)})
    try:
        while True:
            raw = await websocket.receive_text()
            if len(raw.encode("utf-8")) > MAX_MESSAGE_BYTES:
                await websocket.close(code=1009, reason="Message too large")
                break
            try:
                payload = json.loads(raw)
            except json.JSONDecodeError:
                await websocket.send_json({"type": "error", "message": "Invalid JSON"})
                continue
            if not isinstance(payload, dict) or payload.get("type") not in {"state", "chat"}:
                await websocket.send_json({"type": "error", "message": "Unsupported message type"})
                continue
            if payload["type"] == "chat":
                text = payload.get("text")
                if not isinstance(text, str) or not text.strip():
                    continue
                outgoing = {"type": "chat", "text": text.strip()[:300]}
            else:
                state = payload.get("state")
                if not isinstance(state, dict):
                    await websocket.send_json({"type": "error", "message": "state must be an object"})
                    continue
                try:
                    coords = {key: float(state.get(key, 0.0)) for key in ("x", "y", "z")}
                except (TypeError, ValueError):
                    await websocket.send_json({"type": "error", "message": "Invalid player coordinates"})
                    continue
                if not (-100.0 <= coords["x"] <= 100.0 and 0.0 <= coords["y"] <= 100.0 and -100.0 <= coords["z"] <= 100.0):
                    await websocket.send_json({"type": "error", "message": "Player coordinates out of range"})
                    continue
                outgoing = {"type": "state", "state": {"username": room_user["username"], **coords}}
            await broadcast(room_id, outgoing, sender=websocket)
    except WebSocketDisconnect:
        pass
    finally:
        peers.discard(websocket)
        if not peers:
            rooms.pop(room_id, None)
        else:
            await broadcast(room_id, {"type": "presence", "players": len(peers)})
