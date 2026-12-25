# Auth Service: all routes

100 routes, read from the controllers of this service. The same list is in the Postman collection in [`postman/`](../postman/) and, with a request form for each route, in the **All endpoints** tab of the console at `http://localhost:9101/console`.

How to read the tables:

- **Access** says who may call the route. *Public* needs no sign-in. *Signed in* needs a bearer token from the auth service. A role name (for example `ADMIN` or `MODERATOR`) needs a token that carries it. *Internal* is for other Brightforth services and needs the `X-Internal-Api-Key` header.
- **Body** lists the top-level fields of a JSON request. Routes that take a file use `multipart/form-data` and say so.
- A path part in braces, such as `{userId}`, is replaced by an id. A query parameter shows its default in brackets, and optional ones say so.

## Contents

- [Activate](#activate) (2)
- [Activation](#activation) (1)
- [Admin audit](#admin-audit) (1)
- [Admin kyc](#admin-kyc) (3)
- [Admin privacy](#admin-privacy) (1)
- [Admin settings](#admin-settings) (3)
- [Admin social](#admin-social) (1)
- [Admin sponsors](#admin-sponsors) (2)
- [Admin stats](#admin-stats) (1)
- [Admin storage settings](#admin-storage-settings) (6)
- [Admin users](#admin-users) (13)
- [Directory](#directory) (7)
- [Health](#health) (1)
- [Internal (service to service)](#internal-service-to-service) (9)
- [Kyc](#kyc) (2)
- [Kyc files](#kyc-files) (1)
- [Login](#login) (2)
- [Logout](#logout) (1)
- [Me](#me) (2)
- [Open](#open) (1)
- [Passkey](#passkey) (2)
- [Password](#password) (3)
- [People](#people) (1)
- [Places](#places) (2)
- [Privacy](#privacy) (3)
- [Refresh](#refresh) (1)
- [Register](#register) (1)
- [Security](#security) (19)
- [Social](#social) (3)
- [Sponsor applications](#sponsor-applications) (1)
- [Username](#username) (2)
- [Visibility](#visibility) (2)

## Activate

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/auth/activate` | public | Show. Query `token`. |  |
| `POST` | `/api/v1/auth/activate` | public | The page confirms with format=json and stays where it is. Query `token`. Query `format` (optional). |  |

## Activation

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/activation/resend` | public | Resend. | `email` |

## Admin audit

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/admin/audit` | ADMIN | Audit log. |  |

## Admin kyc

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/admin/kyc` | COMPLIANCE or ADMIN | Kyc queue. |  |
| `POST` | `/api/v1/admin/kyc/{id}/decision` | COMPLIANCE or ADMIN | Decide kyc. | `approve` |
| `GET` | `/api/v1/admin/kyc/{userId}/files/{kind}` | COMPLIANCE or ADMIN | Link. |  |

## Admin privacy

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/admin/privacy/run` | ADMIN | Run now. |  |

## Admin settings

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/admin/settings` | ADMIN | Settings. |  |
| `DELETE` | `/api/v1/admin/settings/{key}` | ADMIN | Reset setting. |  |
| `PUT` | `/api/v1/admin/settings/{key}` | ADMIN | Setting. | `value` |

## Admin social

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/admin/social` | ADMIN | Status. |  |

## Admin sponsors

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/admin/sponsors` | COMPLIANCE or ADMIN | Sponsor queue. |  |
| `POST` | `/api/v1/admin/sponsors/{id}/decision` | COMPLIANCE or ADMIN | Decide sponsor. | `approve` |

## Admin stats

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/admin/stats` | ADMIN | Stats. |  |

## Admin storage settings

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/admin/storage-settings` | ADMIN | View. |  |
| `DELETE` | `/api/v1/admin/storage-settings/attachments` | ADMIN | Reset. |  |
| `PUT` | `/api/v1/admin/storage-settings/attachments` | ADMIN | Save. |  |
| `POST` | `/api/v1/admin/storage-settings/attachments/check` | ADMIN | Tries the settings without saving them. |  |
| `GET` | `/api/v1/admin/storage-settings/browse` | ADMIN | The folders inside path. Query `path` (optional). |  |
| `POST` | `/api/v1/admin/storage-settings/folders` | ADMIN | Makes a folder from the picker and returns it, ready to open. |  |

## Admin users

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/admin/users` | ADMIN | List. Query `q` (optional). Query `role` (optional). Query `status` (optional). Query `page` [0] (optional). Query `size` [25] (optional). |  |
| `POST` | `/api/v1/admin/users` | ADMIN | Create. | `firstName`, `lastName`, `email`, `phone`, `country`, `role`, `password` |
| `DELETE` | `/api/v1/admin/users/{id}` | ADMIN | Delete. |  |
| `GET` | `/api/v1/admin/users/{id}` | ADMIN | One. |  |
| `PUT` | `/api/v1/admin/users/{id}` | ADMIN | Edit. | `firstName`, `middleName`, `lastName`, `email`, `phone`, `country`, `address1`, `address2`, `city`, `region`, `postalCode`, `dateOfBirth` |
| `DELETE` | `/api/v1/admin/users/{id}/2fa` | ADMIN | Reset two factor. |  |
| `POST` | `/api/v1/admin/users/{id}/logout` | ADMIN | Logout. |  |
| `PUT` | `/api/v1/admin/users/{id}/otp-channel` | ADMIN | Otp channel. | `channel` |
| `PUT` | `/api/v1/admin/users/{id}/password` | ADMIN | Password. | `password` |
| `POST` | `/api/v1/admin/users/{id}/password-reset` | ADMIN | Password reset. |  |
| `PUT` | `/api/v1/admin/users/{id}/role` | ADMIN | Role. | `role` |
| `PUT` | `/api/v1/admin/users/{id}/status` | ADMIN | Status. | `status`, `reason`, `days` |
| `PUT` | `/api/v1/admin/users/{id}/verification` | ADMIN | Verification. | `kycStatus`, `sponsorStatus` |

## Directory

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/directory/follows/{id}` | signed in | Follows. |  |
| `GET` | `/api/v1/directory/me` | signed in | Me. |  |
| `GET` | `/api/v1/directory/me/followers` | signed in | Followers. |  |
| `GET` | `/api/v1/directory/me/following` | signed in | Following. |  |
| `GET` | `/api/v1/directory/search` | signed in | Search. Query `query`. |  |
| `GET` | `/api/v1/directory/users` | signed in | Users. |  |
| `GET` | `/api/v1/directory/users/{id}` | signed in | User. |  |

## Health

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/health` | public | Health. |  |

## Internal (service to service)

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/internal/erasures` | internal | List. |  |
| `POST` | `/internal/notifications/email` | internal | Email. | `userId`, `subject`, `title`, `message` |
| `POST` | `/internal/people/nearby` | internal | Nearby. | `viewerId`, `exclude`, `limit`, `offset` |
| `GET` | `/internal/revocations` | internal | List. |  |
| `GET` | `/internal/users/by-roles` | internal | For the wallet's staff clean-up: everyone who holds one of these roles. Query `roles`. |  |
| `GET` | `/internal/users/validate-email/{email}` | internal | For the wallet, before it accepts a paybill payment: whether this email belongs to a live, verified account. |  |
| `GET` | `/internal/users/{email}/details` | internal | For the wallet, which is keyed by email: a person's name parts and state. |  |
| `GET` | `/internal/users/{id}` | internal | Internal user. |  |
| `GET` | `/internal/users/{id}/contact` | internal | For the wallet only: who owns a wallet, so a customer can pay the paybill with their phone number as the account number. |  |

## Kyc

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/kyc` | signed in | Kyc. | `idType`, `idNumber`, `country`, `documentUrl`, `selfieUrl` |
| `POST` | `/api/v1/kyc/documents` | signed in | Upload. |  |

## Kyc files

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/kyc-files/{id}` | public | Open. Query `exp`. Query `sig`. |  |

## Login

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/login` | public | Login. | `email`, `password`, `code`, `method` |
| `POST` | `/api/v1/auth/login/prompt` | public | Polled by the sign-in screen while it waits for the owner to enter the number. | `id`, `secret` |

## Logout

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/logout` | public | Logout. | `refreshToken` |

## Me

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/auth/me` | signed in | Me. |  |
| `PUT` | `/api/v1/auth/me` | signed in | Update. | `firstName`, `middleName`, `lastName`, `phone`, `country`, `address1`, `address2`, `city`, `region`, `postalCode`, `dateOfBirth` |

## Open

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/auth/open` | public | Open. With for=secure the page also says what to do once the app is open. Query `for` (optional). |  |

## Passkey

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/passkey/login` | public | Login. | `id`, `authenticatorData`, `clientDataJSON`, `signature` |
| `POST` | `/api/v1/auth/passkey/options` | public | Login options. |  |

## Password

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/password/change` | signed in | Change. | `currentPassword`, `newPassword` |
| `POST` | `/api/v1/auth/password/forgot` | public | Forgot. | `email`, `channel` |
| `POST` | `/api/v1/auth/password/reset` | public | Reset. | `email`, `code`, `newPassword` |

## People

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/auth/people/{id}` | signed in | What anyone signed in may see of one person: the username, and each part they have not hidden. |  |

## Places

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/places/details` | public | Details. Query `id`. Query `session` (optional). |  |
| `GET` | `/api/v1/places/search` | public | Search. Query `q`. Query `country` (optional). Query `session` (optional). |  |

## Privacy

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `DELETE` | `/api/v1/privacy/deletion` | signed in | Cancel. |  |
| `POST` | `/api/v1/privacy/deletion` | signed in | Request. |  |
| `GET` | `/api/v1/privacy/export` | signed in | Export. |  |

## Refresh

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/refresh` | public | Refresh. | `refreshToken` |

## Register

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/register` | public | Register. | `firstName`, `middleName`, `lastName`, `email`, `phone`, `password`, `country`, `address1`, `address2`, `city`, `region`, `postalCode` and more |

## Security

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `PUT` | `/api/v1/auth/security` | signed in | Preferences. | `otpChannel`, `loginCode` |
| `POST` | `/api/v1/auth/security/2fa/disable` | signed in | Disable. | `code` |
| `POST` | `/api/v1/auth/security/2fa/enable` | signed in | Enable. | `code` |
| `POST` | `/api/v1/auth/security/2fa/setup` | signed in | Setup. |  |
| `GET` | `/api/v1/auth/security/activity` | signed in | Activity. |  |
| `POST` | `/api/v1/auth/security/confirm` | signed in | Confirm. | `password`, `code` |
| `POST` | `/api/v1/auth/security/email/confirm` | signed in | Email confirm. | `newEmail`, `code` |
| `POST` | `/api/v1/auth/security/email/start` | signed in | Email start. | `newEmail`, `code` |
| `GET` | `/api/v1/auth/security/passkeys` | signed in | List. |  |
| `POST` | `/api/v1/auth/security/passkeys` | signed in | Register. | `id`, `publicKey`, `clientDataJSON`, `name` |
| `POST` | `/api/v1/auth/security/passkeys/options` | signed in | Register options. |  |
| `DELETE` | `/api/v1/auth/security/passkeys/{id}` | signed in | Remove. |  |
| `GET` | `/api/v1/auth/security/prompts` | signed in | Pending prompts. |  |
| `POST` | `/api/v1/auth/security/prompts/{id}` | signed in | Answer prompt. | `number`, `deny` |
| `PUT` | `/api/v1/auth/security/push` | signed in | Register. | `token` |
| `GET` | `/api/v1/auth/security/sessions` | signed in | Sessions. |  |
| `DELETE` | `/api/v1/auth/security/sessions/{id}` | signed in | Revoke. |  |
| `POST` | `/api/v1/auth/security/verify/{what}/confirm` | signed in | Confirm. | `code` |
| `POST` | `/api/v1/auth/security/verify/{what}/send` | signed in | Send. |  |

## Social

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/social/finish` | public | Finish. | `verifier`, `ticket` |
| `GET` | `/api/v1/auth/social/providers` | public | List. |  |
| `GET` | `/api/v1/auth/social/{provider}/start` | public | Start. Query `challenge`. Query `returnTo` (optional). |  |

## Sponsor applications

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `POST` | `/api/v1/sponsor-applications` | signed in | Apply sponsor. |  |

## Username

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `PUT` | `/api/v1/auth/username` | signed in | Change. | `username` |
| `GET` | `/api/v1/auth/username/check` | signed in | Is this name allowed and free? Query `name` (optional). |  |

## Visibility

| Method | Path | Access | What it does | Body |
|---|---|---|---|---|
| `GET` | `/api/v1/auth/visibility` | signed in | Which parts of my profile other people can see. |  |
| `PUT` | `/api/v1/auth/visibility` | signed in | Switch parts on or off. |  |
