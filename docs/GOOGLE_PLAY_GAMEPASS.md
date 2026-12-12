# Google Play GamePass setup

This branch adds the Android Billing Library client and server-side subscription verification.
Purchases remain unavailable until the store product and server credentials are configured.

## Store product

Configure the production Android application in Play Console:

- Application ID: `ai.gamecloner` (the debug build uses `ai.gamecloner.debug` and is not the production store package).
- Subscription product ID: `gamepass_yearly` (must match `GooglePlayGamePass.PRODUCT_ID`).
- Create an annual auto-renewing base plan and set its USD price to $50. Google Play localizes the displayed price and currency for each buyer; the app must display the Play-provided price, not assume every country pays exactly USD 50.
- Publish the app to an appropriate Play testing track and add adult-managed license testers before testing. Billing is not expected to work from an arbitrary sideloaded APK.

A parent or legal guardian must own/manage the developer account, store configuration and any financial decisions for this project.

## Server configuration

Create a Google Play Developer API service account with the minimum required access to this app. Store its JSON key only as a secret file on the hosting provider; never commit it or put it in the APK.

Set these server environment variables:

- `GOOGLE_PLAY_PACKAGE_NAME=ai.gamecloner`
- `GOOGLE_PLAY_GAMEPASS_PRODUCT_ID=gamepass_yearly`
- `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON=/absolute/path/to/service-account.json`

Also configure `GAME_DB_PATH` to a durable persistent disk path. If the host uses ephemeral storage, user accounts and GamePass entitlements can be lost on restart or redeploy.

## Purchase flow

1. The Android app queries the annual subscription offer from Google Play and launches the Play purchase sheet.
2. Pending purchases do not grant membership.
3. The app sends the purchase token to authenticated `POST /gamepass/verify`.
4. The app attaches a hashed game-account identifier. The server independently checks the token with Google Play Developer API, verifies the package/product/state/expiry and matching account identifier, stores the entitlement, and acknowledges the subscription.
5. `GET /gamepass/status` returns the account-bound entitlement. Reinstalling the app does not erase it when the user signs into the same account.

The client never activates GamePass based only on a local success callback. Do not expose service-account credentials to the client.

## Remaining release checks

- Complete the Play Console product, base plan, service-account permissions and hosting secrets.
- Build and test the release package from a Play testing track with license testers.
- Test purchase, pending payment, cancellation, renewal, expiry, reinstall/restore and refund/revocation cases.
- Add Real-time Developer Notifications so the backend can promptly react to renewals, cancellations, holds, refunds and revocations. The status endpoint re-checks the linked token with Google Play to refresh the current expiry, but RTDN is still needed for timely refund/revocation and lifecycle updates.
- Run a full Android build and server test suite before release. This connector edit has not run those builds.
