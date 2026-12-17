# Auth Service: all routes

Generated from the controllers. Request and response bodies are in the Postman collection and the source.

## AccountSecurityController

| Method | Path |
|---|---|
| `POST` | `/api/v1/auth/security/verify/{what}/send` |
| `POST` | `/api/v1/auth/security/verify/{what}/confirm` |
| `PUT` | `/api/v1/auth/security` |
| `POST` | `/api/v1/auth/security/2fa/setup` |
| `POST` | `/api/v1/auth/security/2fa/enable` |
| `POST` | `/api/v1/auth/security/2fa/disable` |
| `GET` | `/api/v1/auth/security/activity` |
| `POST` | `/api/v1/auth/security/email/start` |
| `POST` | `/api/v1/auth/security/email/confirm` |
| `GET` | `/api/v1/auth/security/sessions` |
| `DELETE` | `/api/v1/auth/security/sessions/{id}` |
| `POST` | `/api/v1/auth/security/confirm` |

## Activation

| Method | Path |
|---|---|
| `POST` | `/api/v1/auth/activation/resend` |
| `GET` | `/api/v1/auth/activate` |
| `POST` | `/api/v1/auth/activate` |

## AuthController

| Method | Path |
|---|---|
| `POST` | `/api/v1/auth/register` |
| `PUT` | `/api/v1/auth/me` |
| `POST` | `/api/v1/auth/login/prompt` |
| `GET` | `/api/v1/auth/security/prompts` |
| `POST` | `/api/v1/auth/security/prompts/{id}` |
| `POST` | `/api/v1/auth/login` |
| `POST` | `/api/v1/auth/refresh` |
| `POST` | `/api/v1/auth/logout` |
| `GET` | `/api/v1/auth/me` |
| `POST` | `/api/v1/kyc` |
| `POST` | `/api/v1/sponsor-applications` |
| `GET` | `/internal/users/{id}` |
| `GET` | `/internal/users/{id}/contact` |
| `GET` | `/internal/users/{email}/details` |
| `GET` | `/internal/users/validate-email/{email}` |
| `GET` | `/internal/users/by-roles` |

## ConsoleController

| Method | Path |
|---|---|
| `GET` | `/console` |
| `GET` | `/console/` |
| `GET` | `/console/{name}` |

## Directory

| Method | Path |
|---|---|
| `GET` | `/api/v1/directory/me` |
| `GET` | `/api/v1/directory/users/{id}` |
| `GET` | `/api/v1/directory/search` |
| `GET` | `/api/v1/directory/users` |
| `GET` | `/api/v1/directory/me/following` |
| `GET` | `/api/v1/directory/me/followers` |
| `GET` | `/api/v1/directory/follows/{id}` |
| `POST` | `/internal/notifications/email` |

## Erasures

| Method | Path |
|---|---|
| `GET` | `/internal/erasures` |

## KycFilesController

| Method | Path |
|---|---|
| `POST` | `/api/v1/kyc/documents` |
| `GET` | `/api/v1/admin/kyc/{userId}/files/{kind}` |
| `GET` | `/api/v1/kyc-files/{id}` |

## PasskeyController

| Method | Path |
|---|---|
| `POST` | `/api/v1/auth/security/passkeys/options` |
| `POST` | `/api/v1/auth/security/passkeys` |
| `GET` | `/api/v1/auth/security/passkeys` |
| `DELETE` | `/api/v1/auth/security/passkeys/{id}` |
| `POST` | `/api/v1/auth/passkey/options` |
| `POST` | `/api/v1/auth/passkey/login` |

## PasswordController

| Method | Path |
|---|---|
| `POST` | `/api/v1/auth/password/change` |
| `POST` | `/api/v1/auth/password/forgot` |
| `POST` | `/api/v1/auth/password/reset` |

## PrivacyController

| Method | Path |
|---|---|
| `GET` | `/api/v1/privacy/export` |
| `POST` | `/api/v1/privacy/deletion` |
| `DELETE` | `/api/v1/privacy/deletion` |
| `POST` | `/api/v1/admin/privacy/run` |

## Push

| Method | Path |
|---|---|
| `PUT` | `/api/v1/auth/security/push` |

## ReviewController

| Method | Path |
|---|---|
| `GET` | `/api/v1/admin/audit` |
| `GET` | `/api/v1/admin/kyc` |
| `POST` | `/api/v1/admin/kyc/{id}/decision` |
| `POST` | `/api/v1/admin/sponsors/{id}/decision` |

## Revocations

| Method | Path |
|---|---|
| `GET` | `/internal/revocations` |

## SocialLoginController

| Method | Path |
|---|---|
| `GET` | `/api/v1/auth/social/providers` |
| `GET` | `/api/v1/auth/social/{provider}/start` |
| `POST` | `/api/v1/auth/social/finish` |

## StaffController

| Method | Path |
|---|---|
| `GET` | `/api/v1/admin/users` |
| `GET` | `/api/v1/admin/users/{id}` |
| `GET` | `/api/v1/admin/stats` |
| `POST` | `/api/v1/admin/users` |
| `PUT` | `/api/v1/admin/users/{id}` |
| `PUT` | `/api/v1/admin/users/{id}/role` |
| `PUT` | `/api/v1/admin/users/{id}/status` |
| `PUT` | `/api/v1/admin/users/{id}/verification` |
| `PUT` | `/api/v1/admin/users/{id}/password` |
| `POST` | `/api/v1/admin/users/{id}/password-reset` |
| `POST` | `/api/v1/admin/users/{id}/logout` |
| `DELETE` | `/api/v1/admin/users/{id}/2fa` |
| `PUT` | `/api/v1/admin/users/{id}/otp-channel` |
| `DELETE` | `/api/v1/admin/users/{id}` |
| `GET` | `/api/v1/admin/sponsors` |
| `GET` | `/api/v1/admin/settings` |
| `PUT` | `/api/v1/admin/settings/{key}` |
| `DELETE` | `/api/v1/admin/settings/{key}` |

## WebConfig

| Method | Path |
|---|---|
| `GET` | `/health` |
