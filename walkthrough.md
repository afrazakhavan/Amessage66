# Security Summary

Following a full security audit of the Android SMS blocker application (`سپر پیامک`), the following vulnerabilities were identified and remediated:

1. **Weak PIN Hashing (Static Single-Pass SHA-256 -> PBKDF2-HMAC-SHA256 + Constant-Time Verification)**
   - **Risk**: `SecurityLockHelper.hashPin` previously computed a single-pass `SHA-256` digest over salt + PIN, making offline brute-force trivial on an extracted DataStore file, and compared hex strings non-constant-time (`==`).
   - **Fix**: Upgraded `hashPin` to `PBKDF2WithHmacSHA256` (65,000 iterations, 256-bit key, automatic fallback to `PBKDF2WithHmacSHA1` only on older providers without HmacSHA256) with explicit `PBEKeySpec.clearPassword()` cleanup and `MessageDigest.isEqual(...)` constant-time digest comparison in `verifyPin`, while preserving seamless legacy verification for previously stored SHA-256 PINs.

2. **Server-Side Request Forgery (SSRF) & Cleartext Transport on Custom Spam Report Endpoint**
   - **Risk**: `SpamReportRemoteClient` and `UserPreferencesRepository` accepted arbitrary `http://` URLs and private/loopback/link-local addresses (e.g., `http://127.0.0.1`, `https://169.254.169.254`, `https://localhost`) and followed HTTP redirects automatically.
   - **Fix**: Added `SecurityLockHelper.validateHttpsEndpointUrl(...)` enforcing strict `https://` scheme, rejecting embedded `userinfo` (`@`), control/whitespace characters, localhost/internal domain suffixes (`.localhost`, `.local`, `.internal`, `.localdomain`), and private/loopback/link-local/CGNAT/ULA/multicast IPv4/IPv6 literals. Applied at both preference persistence (`UserPreferencesRepository`), backup restore, and network dispatch (`SpamReportRemoteClient`), with `followRedirects(false)` and `followSslRedirects(false)` on OkHttp.

3. **Path/Parameter Injection on Gemini Model Name & External URI Spoofing**
   - **Risk**: User-configured `geminiModel` was interpolated directly into the API URL path without allowlist validation, and `sanitizeExternalUrl` allowed `http`/`https` prefixes only via naive string checks without URI parsing or userinfo rejection.
   - **Fix**: Enforced strict allowlist regex `^[a-zA-Z0-9._-]{1,64}$` via `sanitizeGeminiModelName` across `GeminiClassifierClient`, `UserPreferencesRepository`, and `SmsBackupManager`. Hardened `sanitizeExternalUrl` using `java.net.URI` validation to reject non-`http`/`https` schemes (`tel:`, `sms:`, `intent:`, `javascript:`, `file:`, `data:`, `content:`), `@` userinfo spoofing, control characters, and missing domain hosts.

4. **Backup Deserialization Abuse, KDF Downgrade, & Arbitrary `attachmentUri` Injection**
   - **Risk**: Encrypted backups parsed arbitrary `kdf` algorithm strings and unbounded `iterations` from untrusted JSON; backup restore accepted arbitrary `attachmentUri` strings (e.g., `file://`) and unbounded JSON arrays.
   - **Fix**: Restricted `decryptBackupJson` to allowlisted PBKDF2 KDF algorithms (`PBKDF2WithHmacSHA256`, `PBKDF2WithHmacSHA1`), bounded iterations (`10_000..300_000`), and validated salt/IV/ciphertext lengths. Restricted restored `attachmentUri` to `content://` only, sanitized restored `recipient` in inline notification replies (`SmsNotificationActionReceiver`), and capped imported arrays and string fields in `SmsBackupManager` and `UserPreferencesRepository`.

---

## PoC Verification

The remediations are verified by automated unit tests across `SecurityLockHelperTest`, `SpamReportRemoteClientTest`, and `ExampleRobolectricTest`:

- **PIN Hashing & Constant-Time Check (`SecurityLockHelperTest`)**: Confirms generated hashes use `pbkdf2v1$` with 65,000 iterations, valid PINs pass verification, invalid/empty PINs or salts fail, and legacy SHA-256 PIN records remain verifiable during upgrade.
- **SSRF & HTTPS Enforcement (`SecurityLockHelperTest`, `SpamReportRemoteClientTest`)**: Confirms `http://`, `localhost`, `127.0.0.1`, `169.254.169.254`, `192.168.1.1`, `10.0.0.1`, `[::1]`, and `https://user:pass@example.com` are rejected with failures before any network socket is opened, while valid `https://spam.example.ir/report` passes.
- **URI & Model Name Sanitization (`SecurityLockHelperTest`)**: Confirms `javascript:`, `intent://`, `file://`, `tel:`, `sms:`, and `https://evil@bank.ir` return `null`, and invalid Gemini model strings like `gemini/../../evil` fall back to `gemini-2.5-flash`.
- **Encrypted Backup KDF & Iteration Hardening (`ExampleRobolectricTest`)**: Confirms valid AES-256-GCM + PBKDF2 backups round-trip cleanly and tampered KDF (`MD5`) or out-of-range iterations (`100` or `9999999`) are rejected with `BackupWrongPasswordException`.
