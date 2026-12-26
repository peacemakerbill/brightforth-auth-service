<img src="docs/assets/banner.svg" width="100%" alt="Brightforth Auth Service">

# <img src="docs/assets/icons/target.svg" width="28" height="28" alt="">&nbsp;Brightforth Auth Service

[![CI](https://github.com/peacemakerbill/brightforth-auth-service/actions/workflows/ci.yml/badge.svg)](https://github.com/peacemakerbill/brightforth-auth-service/actions/workflows/ci.yml) ![Java 21](https://img.shields.io/badge/Java-21-FF5A36?labelColor=101014) ![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-1F7A4D?labelColor=101014) ![MongoDB database](https://img.shields.io/badge/MongoDB-database-1F7A4D?labelColor=101014) ![Port 9101](https://img.shields.io/badge/Port-9101-4B4B57?labelColor=101014)

This service owns user accounts. It registers people, signs them in, issues the tokens that every other Brightforth service trusts, and runs identity verification (KYC) and staff administration.

It is the only service that holds the JWT private key. The other five verify tokens with the public key and check `/internal/revocations` so that a session ended here is ended everywhere.

Java 21, Spring Boot 4.2, MongoDB. Runs on port `9101`.

## <img src="docs/assets/icons/bolt.svg" width="22" height="22" alt="">&nbsp;Contents

- [What it does](#what-it-does)
- [How it works](#how-it-works)
- [Getting started](#getting-started)
- [Configuration](#configuration)
- [API](#api)
- [The console and Postman](#the-console-and-postman)
- [Project layout](#project-layout)
- [Testing](#testing)
- [Deployment](#deployment)
- [Troubleshooting](#troubleshooting)

## <img src="docs/assets/icons/target.svg" width="22" height="22" alt="">&nbsp;What it does

<img src="docs/assets/flow.svg" width="100%" alt="How the Auth Service works">

- Sign in with email or username, Google, Facebook, GitHub or a passkey
- Second factor by a one-time code sent by email, an authenticator app for accounts that already use one, or a number-matching prompt on another device
- Every email ends in a button that opens the app, and falls back to the website only when there is no app. Security alerts say Secure my account
- Password reset by email or SMS, email change, session and security activity
- KYC document review and sponsor applications
- Roles: `USER`, `SPONSOR`, `MODERATOR`, `COMPLIANCE`, `FINANCE`, `ADMIN`
- Data export and account deletion

<img src="docs/assets/divider.svg" width="100%" alt="">

## <img src="docs/assets/icons/map.svg" width="22" height="22" alt="">&nbsp;How it works

Every other service trusts the tokens this one signs, so this is the service to understand first. The diagrams below move on their own and run in a loop. Each step is numbered in the order it happens.

### Creating an account

<img src="docs/assets/seq-register.svg" width="100%" alt="Sequence: register and activate an account">

An account cannot sign in until its email or phone has been activated. The activation link and code are valid for 24 hours.

### Signing in

<img src="docs/assets/seq-login.svg" width="100%" alt="Sequence: sign in with a second step">

The second step is chosen by the person, except for staff: every role other than a plain account or a sponsor always has one (the setting *Staff need a second step to sign in*, on by default). When it is on, the first request is answered with `428 Precondition Required` and the list of methods that are allowed: `totp` (an authenticator app) comes first when it is enabled, otherwise `otp`. Staff without an authenticator app get their code by email, whatever channel they picked. The app then repeats the request with the code.

**Authenticator apps.** The server decides who is offered one, never the app. An account sees the option only when it already uses an authenticator app, or when the setting *Let accounts without one set up an authenticator app* is on (off by default). With it off, `POST /api/v1/auth/security/2fa/setup` answers 403. `GET /api/v1/auth/me` returns `authenticatorAvailable` for the app to read.

**Buttons in emails.** Each email ends in a button to `GET /api/v1/auth/open`, which tries the app first (`brightforth://`, or an Android intent) and moves to `APP_WEB_URL` only when no app took over. Security alerts for a new sign-in, a changed password, email or username, and a changed second step use `?for=secure`: the button reads Secure my account and the page lists what to do once the app is open. The sign-in alert shows the device, address and time.

**Sign-in limits.** Failed attempts are counted, and a person who goes over a limit has to wait.

| Counted by | Limit |
|---|---|
| One person from one address | 5 a minute, 15 in 15 minutes, 40 in 6 hours |
| One address | 100 in 15 minutes |
| One account | 100 in an hour |

### Tokens and sessions

<img src="docs/assets/seq-tokens.svg" width="100%" alt="Sequence: how other services verify a token">

| Item | Lasts | Notes |
|---|---|---|
| Access token | 15 minutes | RS256 JWT, signed with the private key that only this service holds |
| Session (refresh) | 30 days | Exchanged at `/api/v1/auth/refresh`, ended at `/api/v1/auth/logout` |
| Activation link and code | 24 hours | Sent when the account is created |
| Password reset code | 15 minutes | Sent by email or SMS |
| One-time sign-in code | 10 minutes | Only for people who chose the `otp` second step |

### Signing in with a social account

<img src="docs/assets/seq-social.svg" width="100%" alt="Sequence: social sign-in with a verifier and a challenge">

The app invents a random verifier and sends only its SHA-256 hash to start the sign-in. Only the app that started the sign-in knows the verifier, so a stolen ticket or code is of no use to anyone else.

### Identity verification and sponsors

Creating a campaign needs a verified identity, and some campaigns need an approved sponsor too.

```mermaid
stateDiagram-v2
    [*] --> NONE
    NONE --> PENDING : documents submitted
    PENDING --> VERIFIED : staff approve
    PENDING --> REJECTED : staff reject
    REJECTED --> PENDING : documents submitted again
    VERIFIED --> [*]
```

```mermaid
stateDiagram-v2
    [*] --> NONE
    NONE --> PENDING : verified person applies
    PENDING --> APPROVED : staff approve
    PENDING --> REJECTED : staff reject
```

A sponsor application is refused until the identity is `VERIFIED`. Giving someone the `SPONSOR` role marks them `APPROVED`.

### Finding people

`GET /api/v1/directory/search?query=` finds people by username, by name, or by the start of their email address. An email address is matched and shown only when its owner has not hidden it. The other directory routes (`/api/v1/directory/me`, `users`, `users/{id}`, `me/following`, `me/followers` and `follows/{id}`) give the app the same short person record: name, username, profile picture (`profilePictureUrl`) and cover photo (`coverUrl`). The social and messenger services use these routes to show names and pictures.

### What is stored

| Field | Values and meaning |
|---|---|
| `role` | `USER`, `SPONSOR`, `MODERATOR`, `COMPLIANCE`, `FINANCE`, `ADMIN` |
| `status` | `ACTIVE`, `SUSPENDED` (until a date, then active again), `DEACTIVATED`, `BANNED`, `ARCHIVED`. Only `ACTIVE` accounts can sign in |
| `kycStatus` | `NONE`, `PENDING`, `VERIFIED`, `REJECTED` |
| `sponsorStatus` | `NONE`, `PENDING`, `APPROVED`, `REJECTED` |
| `socialIds` | One entry per linked provider, written `provider:id` |
| `idHash` | A keyed hash of the identity document number |
| `totp`, `backupCodes` | Authenticator app secret and one-time backup codes |
| `deleteAt` | Set when the person asks to delete the account |

Passwords are stored as bcrypt hashes with cost 12 and never leave this service.

## <img src="docs/assets/icons/rocket.svg" width="22" height="22" alt="">&nbsp;Getting started

To run the whole platform at once, start with the [root repository](https://github.com/peacemakerbill/brightforth). The steps below run this service by itself.

### 1. Install the requirements

- JDK 21 (`java -version` should say 21)
- MongoDB 7 or 8, as a replica set
- Git

Maven is not needed. The wrapper (`./mvnw`) downloads it.

### 2. Start MongoDB

Brightforth needs MongoDB running as a replica set (a single node is fine). If you do not have one, Docker is the quickest way:

```bash
docker run -d --name brightforth-mongo -p 27017:27017 -v brightforth-mongo:/data/db mongo:8 --replSet rs0
sleep 5
docker exec brightforth-mongo mongosh --quiet --eval 'rs.initiate()'
```

If you already run `mongod` yourself, add `replication: { replSetName: rs0 }` to `/etc/mongod.conf`, restart it and run `mongosh --eval 'rs.initiate()'` once.

### 3. Create the keys

```bash
git clone https://github.com/peacemakerbill/brightforth-auth-service.git
cd brightforth-auth-service
cp .env.example .env
```

Generate a key pair and an internal key once, and use the same values across the platform:

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt.pem

echo "JWT_PRIVATE_KEY=$(openssl pkcs8 -topk8 -nocrypt -in jwt.pem -outform DER | base64 | tr -d '\n')"
echo "JWT_PUBLIC_KEY=$(openssl pkey -in jwt.pem -pubout -outform DER | base64 | tr -d '\n')"
echo "INTERNAL_API_KEY=$(openssl rand -hex 32)"
```

Paste the output into `.env`. Keep `jwt.pem` somewhere safe and out of git.

### 4. Point it at your database

In `.env`, set all three values as above. `MONGODB_URI` already points at the MongoDB from step 2:

```
MONGODB_URI=mongodb://localhost:27017/brightforth_auth?replicaSet=rs0&directConnection=true
```

Set `ADMIN_EMAIL` and `ADMIN_PASSWORD` before the first start if you want an admin account created for you.

While `MAIL_HOST` is empty, activation and reset codes are printed in the service log, so you can register and sign in locally without an email provider.

### 5. Run it

```bash
./mvnw spring-boot:run
```

On Windows use `mvnw.cmd spring-boot:run`. Check that it is up:

```bash
curl http://localhost:9101/health
```

Then open **http://localhost:9101/console** to try the API from the browser. The same page is also served on its own at **http://localhost:9201** by `./dev.sh start` (Python's `http.server` on the console folder).

## <img src="docs/assets/icons/sliders.svg" width="22" height="22" alt="">&nbsp;Configuration

Settings are read from environment variables, or from `.env` in the project root. `.env` is git-ignored.

| Variable | Required | Default | Description |
|---|---|---|---|
| `MONGODB_URI` | yes | `mongodb://localhost:27017/brightforth_auth?replicaSet=rs0&directConnection=true` | MongoDB connection string. Must be a replica set |
| `JWT_PUBLIC_KEY` | yes |  | RSA public key that verifies tokens. Base64 DER. Same value in all six services |
| `INTERNAL_API_KEY` | yes |  | Key for service-to-service calls. At least 32 characters. Same value in all six services |
| `SERVER_PORT` | no | `9101` | HTTP port |
| `ALLOWED_ORIGINS` | production | `http://localhost:*,http://127.0.0.1:*` | Origins allowed by CORS, comma separated. Social sign-in may also return to any origin listed here, which is how the consoles on ports 9101 to 9210 can use it |
| `CONSOLE_ENABLED` | no | `true` | Serves the test console at `/console`. **Set to `false` in production** |
| `SOCIAL_SERVICE_URL` | production | `http://localhost:9102` | Base URL of the social service, for followers and following |
| `JWT_PRIVATE_KEY` | yes |  | RSA private key that signs tokens. Base64 DER, PKCS#8 |
| `KYC_HASH_PEPPER` | yes |  | At least 32 characters. Keys the hash of ID numbers |
| `KYC_HASH_PEPPER_PREVIOUS` | no |  | Older peppers, comma separated. Needed after rotating where `.kyc-keyring` does not persist |
| `KYC_KEYRING_FILE` | no | `.kyc-keyring` | Where rotated peppers are remembered. Put it on persistent storage |
| `ADMIN_EMAIL` | no |  | First admin account, created on startup if no admin exists |
| `ADMIN_PASSWORD` | no |  | Password for that first admin |
| `MAIL_HOST` | production |  | SMTP server for activation and reset emails |
| `MAIL_PORT` | no | `587` | SMTP port |
| `MAIL_USERNAME` | production |  | SMTP user |
| `MAIL_PASSWORD` | production |  | SMTP password |
| `MAIL_FROM` | no | `no-reply@brightforth.local` | Sender address |
| `MAIL_LOG_CODES` | no | `false` | Prints codes to the log when mail or SMS is not configured. For local development only; `.env.example` turns it on |
| `SMS_API_KEY` | no |  | Africa's Talking API key |
| `SMS_USERNAME` | no | `sandbox` | Africa's Talking username |
| `SMS_SENDER_ID` | no |  | Approved sender ID |
| `AUTH_PUBLIC_URL` | production | `http://localhost:9101` | Public address of this service, used in OAuth callbacks and in the buttons of emails. It must be reachable from a phone for the buttons to work |
| `SOCIAL_<PROVIDER>_CLIENT_ID` | no |  | For `GOOGLE`, `FACEBOOK`, `GITHUB`. A provider appears once configured |
| `SOCIAL_<PROVIDER>_CLIENT_SECRET` | no |  | For `GOOGLE`, `FACEBOOK`, `GITHUB` |
| `SOCIAL_TEST_BASE` | no |  | Base address of a stand-in provider, used by the tests. Leave empty |
| `APP_WEB_URL` | no | `http://localhost:2000` | Where the web app runs. Activation and reset links in emails point here |
| `GOOGLE_MAPS_API_KEY` | no |  | Address suggestions from Google Places. Without it the service uses OpenStreetMap |
| `PLACES_OSM_URL` | no | `https://photon.komoot.io` | The OpenStreetMap search service used for address suggestions when there is no Google key |
| `PASSKEY_RP_ID` | production | `localhost` | Your domain, without scheme or port |
| `SWAGGER_ENABLED` | no | `true` | Serves `/swagger-ui.html` |
| `FIREBASE_CREDENTIALS_FILE` | no |  | Path to a Firebase service account key, for push notifications |

### Social sign-in

Each provider needs an app registered with it. Register this callback address, with `localhost:9101` replaced by your `AUTH_PUBLIC_URL` once the service is public:

```
http://localhost:9101/api/v1/auth/social/<google|facebook|github>/callback
```

| Provider | Where | What to do |
|---|---|---|
| Google | Google Cloud console, APIs and Services, Credentials | Create an OAuth client ID of type Web application. Add the callback under Authorized redirect URIs. While the consent screen is in testing, add your own address as a test user |
| Facebook | developers.facebook.com | Create an app, add Facebook Login, and put the callback under Valid OAuth Redirect URIs. The app ID and secret are under Settings, Basic. In development mode only people with a role on the app can sign in |
| GitHub | Settings, Developer settings, OAuth Apps | Register a new OAuth App with the callback as its Authorization callback URL, then generate a client secret |

Put the client ID and secret in `.env` (`SOCIAL_GOOGLE_CLIENT_ID`, `SOCIAL_GOOGLE_CLIENT_SECRET` and so on), restart the service, and the button appears on the sign-in screen. Sign in to the auth console as an admin and open Social sign-in to see which providers are ready and the exact callback address for each. Signing in again with the same provider finds the same account. A provider sign-in that fails, or is cancelled, returns to the app with the reason.

### File storage

Files are kept in a folder you choose, and the same settings work in every Brightforth service. Each service adds its own folder name, so with the defaults this service writes to `~/MyProjects/file-storage/BrightForth/auth`. To use a NAS, mount the share on the machine first, then set `STORAGE_MODE=NETWORK` and the mount path. The service never mounts anything itself, and with `STORAGE_NETWORK_REQUIRE_MOUNT=true` it refuses to write when the share is not mounted, so a dropped share cannot quietly fill the local disk.

| Variable | Required | Default | Description |
|---|---|---|---|
| `STORAGE_MODE` | no | `LOCAL` | `LOCAL` for a folder on this machine, `NETWORK` for a mounted share |
| `STORAGE_ROOT` | no | `~/MyProjects/file-storage/BrightForth` | The shared folder in `LOCAL` mode |
| `STORAGE_NETWORK_MOUNT_PATH` | in `NETWORK` mode |  | Where the share is mounted, for example `/mnt/nas` |
| `STORAGE_NETWORK_DIRECTORY` | no | `BrightForth` | The folder inside the share |
| `STORAGE_NETWORK_REQUIRE_MOUNT` | no | `true` | Refuse to write unless the mount path really is a network share |
| `STORAGE_NETWORK_PROTOCOL` | no | `SMB` | Only used in the message shown when the share is missing |
| `STORAGE_ALLOWED_ROOTS` | no | the two folders above | Folders an administrator may choose in the console, separated by commas |

An administrator can also change the folder from the **Storage** tab of the console. The tab has a folder picker and a Test button that creates the folder and writes a small file before anything is saved. A folder chosen there wins over `.env` until **Reset to .env** is pressed. Files saved in an earlier folder are still found after a change, so moving storage never loses a file.

Identity documents uploaded for KYC are kept here too, in a `kyc` folder, and are only reachable through links that expire after five minutes. Documents uploaded before this was added are still in the database and are still served.


## <img src="docs/assets/icons/route.svg" width="22" height="22" alt="">&nbsp;API

All `/api/v1` endpoints expect `Authorization: Bearer <access token>` unless they are part of signing in. `/internal` endpoints are for other Brightforth services and must not be exposed to the internet.

The endpoints you will use most:

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/v1/auth/register` | Create an account |
| `POST` | `/api/v1/auth/login` | Sign in |
| `POST` | `/api/v1/auth/refresh` | Exchange a refresh token |
| `POST` | `/api/v1/auth/logout` | End the session |
| `POST` | `/api/v1/auth/password/forgot` | Request a reset code |
| `POST` | `/api/v1/kyc/documents` | Upload KYC documents |
| `GET` | `/api/v1/admin/users` | List users (staff) |

All 99 routes are in [docs/api.md](docs/api.md), with who may call each one and the fields of its request body. Each can also be tried from the **All endpoints** tab of the [console](#the-console-and-postman), and a Postman collection with a request for every route is in [`postman/`](postman/).

## <img src="docs/assets/icons/monitor.svg" width="22" height="22" alt="">&nbsp;The console and Postman

There are two ways to try this service without the app.

### The console

The console is a small web page that talks to the service the way the app does. `./dev.sh start` serves it on its own at **http://localhost:9201**, and the service serves the same files at **http://localhost:9101/console** unless `CONSOLE_ENABLED=false`. It is for development only. Do not publish it.

**Signing in and signing up.** Every step is its own page with its own address, the same steps as the app: sign in (`#/signin`), create account in two steps (`#/signup`, then `#/signup/details`), check your email (`#/sent`), forgot password (`#/forgot`), set a new password with the 6 digit code (`#/reset`), resend the activation link (`#/resend`) and the second step for accounts that use an authenticator app, an OTP or a prompt (`#/verify`). The sign in page also offers a passkey. Google, GitHub and Facebook appear under sign in and under create account with their own logos, which follow the light or dark look. A provider works when its client ID and secret are in the auth service `.env` and the administrator has switched it on. Until then pressing it explains what is missing. Signing in with a provider for the first time creates the account, so it is also the way to sign up. If the auth service on port 9101 is not running, the page says so.

**Appearance.** The palette button in the top bar opens the same choices as the app: light, dark or the device setting, four styles (Gallery, Ledger, Stream and Network, each with a light and a dark version), eight fonts and four text sizes. The change applies at once and is remembered by the browser for that console's address, so each console on its own port keeps its own choice. Fonts are loaded from Google Fonts when chosen; without a connection a system font is used.

**Tabs.** Profile, Edit details, Verify identity, Become a sponsor, Change password, Security, My devices, Passkeys, My data and People. Administrators also see Users, Social sign-in, Settings, Audit log, KYC queue, Sponsor decisions and Storage.

**All endpoints.** The last tab, under the Developer heading, lists every route of this service (99 in all), grouped by area and searchable. Each route shows who may call it, then a form with its path values, query parameters, a sample JSON body or a file picker, and a Send button. The answer appears under the form and in the traffic panel on the right. Deleting and money-moving routes ask first. Routes that need the internal API key have a field for it. Nothing is saved in the page; the list is generated from the controllers when the console is built.

### Postman

[`postman/Brightforth-Auth.postman_collection.json`](postman/Brightforth-Auth.postman_collection.json) holds a request for every route of the service, in folders that follow the paths. Import it, then:

1. Open the collection variables. Set `email` and `password` to an account that exists. `baseUrl` is `http://localhost:9101` and `authUrl` is `http://localhost:9101`.
2. Run **Login (run this first)**. Its test script stores `token` and `userId` for the other requests.
3. Call anything. A request's description says who may call it. Admin requests need an account with that role.

Path values such as `{{postId}}` are collection variables too: fill them in from earlier answers. Keep `internalApiKey` in your own copy of the collection and never commit it.

## <img src="docs/assets/icons/folder.svg" width="22" height="22" alt="">&nbsp;Project layout

```text
src/main/java/com/brightforth/auth/
├── controllers/     HTTP endpoints
├── services/        business logic
├── models/          MongoDB documents, with enums in models/enums/
├── repositories/    database access
├── dto/             request and response types
├── clients/         calls to other services
├── config/          Spring configuration
├── security/        token checks and access rules
├── exceptions/      error types and handlers
├── events/          application events
└── utils/           stateless helpers
```

A package appears only when the service has something to put in it.

- ID numbers are stored as a keyed hash, never in clear text. Losing every pepper means duplicate-ID detection stops matching old records, so back up `KYC_HASH_PEPPER`.
- Passwords are hashed with bcrypt at cost 12. Sign-in, reset and code entry are rate limited.

## <img src="docs/assets/icons/flask.svg" width="22" height="22" alt="">&nbsp;Testing

```bash
./mvnw verify
```

This is the same command CI runs on every push and pull request.

The integration tests start the real service against MongoDB and are skipped unless you give them a throwaway database:

```bash
BRIGHTFORTH_TEST_MONGODB_URI="mongodb://localhost:27017/brightforth_test" ./mvnw verify
```

CI starts a MongoDB replica set and sets this variable, so these tests run on every push.

## <img src="docs/assets/icons/cloud.svg" width="22" height="22" alt="">&nbsp;Deployment

### Docker

```bash
docker build -t brightforth-auth-service .
cp deploy/env/production.env.example production.env   # fill this in, do not commit it
docker run -d --name brightforth-auth-service --restart unless-stopped \
  --env-file production.env -p 127.0.0.1:9101:9101 brightforth-auth-service
```

The port is bound to `127.0.0.1` on purpose. Put a reverse proxy with TLS in front of it. The [root repository](https://github.com/peacemakerbill/brightforth#deploying-to-a-server) has a complete walkthrough for running all services on one server.

### Hosting platforms

Starting configurations are included. They have not all been exercised against the live platforms, so read them before you rely on them.

| Platform | File | Command or step |
|---|---|---|
| Render | [`deploy/render.yaml`](deploy/render.yaml) | New Blueprint, with blueprint path `deploy/render.yaml` |
| Fly.io | [`deploy/fly.toml`](deploy/fly.toml) | `fly deploy -c deploy/fly.toml` |
| Railway | [`deploy/railway.json`](deploy/railway.json) | Set the config file path to `deploy/railway.json` |
| Coolify or a VPS | [`deploy/docker-compose.coolify.yml`](deploy/docker-compose.coolify.yml) | Fill in `deploy/env/production.env`, then `docker compose -f deploy/docker-compose.coolify.yml up -d --build` |

### Before going live

- [ ] New keys and secrets, none reused from development
- [ ] `ALLOWED_ORIGINS` set to your real frontend address
- [ ] `CONSOLE_ENABLED=false`
- [ ] `/internal/**` blocked at the proxy
- [ ] MongoDB has authentication enabled and is backed up
- [ ] `MAIL_LOG_CODES=false` and `SWAGGER_ENABLED=false`

## <img src="docs/assets/icons/bug.svg" width="22" height="22" alt="">&nbsp;Troubleshooting

| Problem | What to check |
|---|---|
| Startup fails on `jwt.private-key` | `JWT_PRIVATE_KEY` is empty or wrapped over several lines. It must be one line of Base64 |
| No activation email | With `MAIL_HOST` empty, the code is in the service log |
| A social button is missing | That provider's client ID and secret are not set |
| `401` on every request | The token has expired, or `JWT_PUBLIC_KEY` does not match the key pair the auth service signs with |
| CORS error in the browser | Add the frontend origin to `ALLOWED_ORIGINS` and restart |
| Port 9101 already in use | Find the process with `lsof -i :9101`, or set `SERVER_PORT` |

## <img src="docs/assets/icons/link.svg" width="22" height="22" alt="">&nbsp;Other repositories

| Repository | Contents |
|---|---|
| [brightforth](https://github.com/peacemakerbill/brightforth) | Start here: architecture, local setup, production deployment |
| **brightforth-auth-service** (this repository) | Accounts, sign-in, 2FA, passkeys, KYC, roles |
| [brightforth-social-service](https://github.com/peacemakerbill/brightforth-social-service) | Profiles, feed, follows, reviews, reports |
| [brightforth-messenger-service](https://github.com/peacemakerbill/brightforth-messenger-service) | Chats, groups, statuses, files, voice and video calls |
| [brightforth-funding-service](https://github.com/peacemakerbill/brightforth-funding-service) | Campaigns, contributions, milestone releases, refunds |
| [brightforth-wallet-service](https://github.com/peacemakerbill/brightforth-wallet-service) | Double-entry ledger, M-Pesa deposits, withdrawals |
| [brightforth-ai-service](https://github.com/peacemakerbill/brightforth-ai-service) | Campaign coach, translation, scam screening |
| [brightforth-flutter-frontend](https://github.com/peacemakerbill/brightforth-flutter-frontend) | The app, for web, Android, iOS and desktop |

---

Built in Nairobi by [Bill Graham Peacemaker](https://github.com/peacemakerbill).
