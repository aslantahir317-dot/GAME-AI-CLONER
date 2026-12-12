# Engine foundation

The Android app uses OpenGL ES 2.0 for rendering. The engine is split into independently testable layers:

1. World model: stable entity IDs, transforms, object operations and versioned JSON scenes.
2. Renderer: meshes, materials, camera, lighting and asset loading.
3. Physics: fixed-step simulation, collision shapes and character controller.
4. Input: touch, gamepad and accessibility-aware controls.
5. Networking: authoritative server protocol, snapshots and interpolation.

Scene data is independent of OpenGL. This allows an editor, undo/redo and multiplayer synchronization to be added without putting game rules in rendering code.

Keep gameplay assets and mechanics original. Never depend on another platform's private implementation.
