# Scene format v1

The scene document uses a format marker of game-ai-cloner-scene, version 1, and an objects array. Each object stores a stable ID, display name, ARGB color, position and scale vectors.

The Android WorldModel supports add, move, resize, remove, serialization and validated loading. Loading rejects unknown formats and versions and scenes above 5,000 objects. Rendering and disk persistence remain separate layers.

This is original scene data, not an extractor for another game's private assets or code.
