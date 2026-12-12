# Roblox OAuth integration setup

## Current implementation status

The Android app exposes a Roblox setup dialog that opens official Roblox documentation and Creator Dashboard. **It does not currently authenticate, store Roblox tokens, list experiences, or rename anything.** This is intentional until an OAuth application is properly registered and tested.

## Requirements before implementation can be enabled

1. An eligible, verified app developer registers the OAuth application in Roblox Creator Dashboard. Roblox may require developer identity verification to register/publish OAuth apps.
2. Register a redirect URI for the Android public client, such as a dedicated app URI, if Roblox accepts it for the app configuration.
3. Use Authorization Code with PKCE (S256). Roblox requires PKCE for public/mobile clients. Never embed a client secret in the APK.
4. Request the minimum scopes. For profile identity use `openid profile`; editing an authorized user's experience requires the appropriate Open Cloud permission, including `universe:write`. Verify exact endpoint scope requirements against current Roblox docs before release.
5. Store tokens securely on-device, validate OAuth `state`, validate the redirect URI, support revocation, and never log tokens or authorization codes.
6. Let the user choose the exact experience. AI may only prepare a proposed title/description. Show a preview and require an explicit confirmation before making a PATCH request.

## Teen safety

A parent/guardian should supervise app registration and account authorization. Do not ask the user to share a Roblox password, .ROBLOSECURITY cookie, one-time code, or identity document with this app or an AI agent. Do not bypass Roblox age or identity requirements.

## Official documentation

- https://create.roblox.com/docs/cloud/auth/oauth2-overview
- https://create.roblox.com/docs/cloud/auth/oauth2-registration
- https://create.roblox.com/docs/cloud/auth/oauth2-develop
- https://create.roblox.com/docs/cloud/reference/features/universes
- https://create.roblox.com/docs/cloud/reference/scopes
