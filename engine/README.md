# Engine foundation

The first Android milestone is an OpenGL ES 2.0 renderer embedded in the app. The next engine layers should remain independent:

1. **World:** entities, transforms, components and scene serialization.
2. **Renderer:** meshes, materials, camera, lighting and asset loading.
3. **Physics:** fixed-step simulation, collision shapes and character controller.
4. **Input:** touch, gamepad and accessibility-aware controls.
5. **Networking:** authoritative server protocol, snapshots and interpolation.

Keep gameplay assets and mechanics original. Avoid depending on another platform's private implementation.
