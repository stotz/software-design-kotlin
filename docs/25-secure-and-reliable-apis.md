# 25. Secure and reliable APIs

[Project](../README.md) | [Overview](README.md)

How an API behaves when requests arrive twice, clients are old, and callers are not who they claim to be. Basics on API design are in [section 7](07-api-design.md), permissions and audit logs in [section 24](24-security-and-recovery.md).

The rules apply to any API. The examples are payments where money makes the point clear, otherwise documents, links or events. "Tested" means run by us with Kotlin 2.5 and JDK 21. Everything else is stated from reading. This chapter does not replace a security review.

**Contents:** [Kinds of API](#251-what-kind-of-api-is-it) | [Same request twice](#252-the-same-request-twice) | [Lost changes](#253-changes-that-overwrite-others) | [Long operations](#254-operations-that-take-long) | [Lists](#255-long-lists) | [Values in JSON](#256-values-in-json) | [Changes](#257-changing-an-api) | [Tokens](#258-tokens) | [OAuth](#259-oauth-2) | [Browsers](#2510-browsers) | [On behalf of a user](#2511-calls-on-behalf-of-a-user) | [Access to one thing](#2512-access-to-exactly-one-thing) | [Foreign addresses](#2513-fetching-foreign-addresses) | [Webhooks](#2514-webhooks-and-signed-requests) | [Limits](#2515-limits) | [Checklist](#2516-checklist)

## 25.1 What kind of API is it

Most disputes about API rules come from people who have different kinds in mind.

| Kind | Example | Who is the caller | Can you change all clients? | Largest risk |
|---|---|---|---|---|
| Public | Weather data, maps | Anybody with a key | No | Load, scraping, costs |
| Partner | Payments, orders, patient data | Known company, contract | Slowly, by agreement | Wrong or repeated orders, stolen key |
| Own web application | Shop, intranet | User in a browser | Yes, with the next page load | Foreign pages act in the name of the user |
| Own app | Mobile, desktop | User on a device you do not control | No, old versions stay for years | Secrets in the app, old versions |
| Internal service | Price service, search | Another service of yours | Yes, but not at the same moment | "It is internal, so no check is needed" |
| Incoming webhook | Build server, payment provider | A service that calls you | No | Forged and repeated calls |

**Remember**
- Write down the kind before discussing versions, tokens or limits.
- Internal is not a protection. One server that was taken over, or one request that was redirected ([25.13](#2513-fetching-foreign-addresses)), and the caller is inside.
- An API often starts as internal and becomes a partner API later. Identity of the caller and the possibility to change it are hard to add afterwards.

**Read:** API ch. 3-4 | ApiSec ch. 1

## 25.2 The same request twice

**Problem:** The client gets no answer. It cannot know whether the request arrived (TDS p. 59). If it tries again, the order may be executed twice. If not, maybe never.

**Solution:** The client invents an ID and sends it with every attempt. The server stores ID and answer. Four details decide whether this works:

| Gap | Consequence |
|---|---|
| Looking up first, storing later | Two attempts at the same time are both executed. The example in ApiPatterns p. 379 does this (tested) |
| Storing after the effect, in a different system | Crash in between: executed, but unknown |
| ID alone as the key | Two clients with the same ID. One gets the answer of the other |
| Content is not compared | Wrong reuse of an ID returns the answer to a different request |

```kotlin
/** [client] comes from the login, [id] from the request. */
data class RequestKey(val client: String, val id: String)

data class StoredRequest(val fingerprint: String, val answer: String?)

/** Table with a unique index on client and id. All calls run in the surrounding transaction. */
interface RequestTable {
    /** False if the key exists. Waits if another transaction is inserting the same key at this moment. */
    fun insert(key: RequestKey, fingerprint: String): Boolean
    fun find(key: RequestKey): StoredRequest?
    fun complete(key: RequestKey, answer: String)
}

interface Transactions {
    /** Commits after [block], rolls back if it throws. */
    fun <T> run(block: (RequestTable) -> T): T
}

sealed interface Outcome {
    data class Answer(val text: String, val repeated: Boolean) : Outcome

    /** Same ID, different content. A mistake of the client, HTTP 422. */
    data object DifferentContent : Outcome
}

class OnceOnly(private val transactions: Transactions) {
    /** [action] changes data in the same transaction. What leaves the system goes through the outbox. */
    fun handle(key: RequestKey, body: ByteArray, action: () -> String): Outcome {
        require(key.id.length in 16..100) { "Request ID must have 16 to 100 characters" }
        val fingerprint = sha256(body)
        return transactions.run { table ->
            if (table.insert(key, fingerprint)) {
                val answer = action()
                table.complete(key, answer)
                Outcome.Answer(answer, repeated = false)
            } else {
                val stored = checkNotNull(table.find(key)) { "Request disappeared: $key" }
                if (stored.fingerprint != fingerprint) {
                    Outcome.DifferentContent
                } else {
                    Outcome.Answer(checkNotNull(stored.answer) { "Request without answer: $key" }, repeated = true)
                }
            }
        }
    }
}

fun sha256(bytes: ByteArray): String =
    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
```

The insert comes first and decides. In SQL:

```sql
INSERT INTO request (client, id, fingerprint)
VALUES (:client, :id, :fingerprint)
ON CONFLICT DO NOTHING
```

**Tested** with a table in memory that locks and rolls back: 50 attempts at the same time and one execution, an exception in the action that leaves the ID free for the next attempt, two clients with the same ID, and the same ID with different content.

**Remember**
- Compute the fingerprint from the bytes received, not from a converted object. With a different order of the fields the same object gives another hash (tested with the book's example).
- Store only final answers. If the action fails because something is briefly unavailable, the transaction is rolled back, and the next attempt may succeed. A definite "no" is an answer and is stored.
- How long to keep the ID: longer than any client may repeat. ApiPatterns suggests five minutes (p. 380). That suits a chat. For orders and payments think in days, and add a business key that stays unique forever, such as the order number.
- After the time has expired, the same ID means a new order. Tell the client, for example with a maximum age in the request.
- An `Idempotency-Key` header is being standardized, but is still a draft ([IETF](https://datatracker.ietf.org/doc/draft-ietf-httpapi-idempotency-key-header/), version 09 of November 2026).
- Reading needs none of this.

**Code:** [OnceOnly.kt](../integration/src/main/kotlin/ch/typedef/design/integration/request/OnceOnly.kt) with a real table. In addition it reports `StillRunning` if an earlier attempt takes longer than the lock timeout

**Read:** ApiPatterns ch. 26 | TDS ch. 4 | [8.3](08-integration-and-messaging.md#83-idempotency) for messages

## 25.3 Changes that overwrite others

**Problem:** Two people open the same document, both save. The second overwrites the first without noticing. And a subtle case from ApiSec (p. 507): a `PUT` is repeated after a lost answer. In the meantime a colleague deleted the document because it contained confidential data. The repetition brings it back. `PUT` is idempotent, and still the result is wrong.

**Solution:** The client says which version it has seen. HTTP has `ETag` and `If-Match` for this, and `If-None-Match: *` for "only if it does not exist yet". (ApiSec writes `If-Matches`. That header does not exist.)

```kotlin
data class Page(val text: String, val version: Long)

sealed interface Saved {
    data class Ok(val page: Page) : Saved
    data object Changed : Saved // HTTP 412, the client loads again and decides again
    data object Missing : Saved // HTTP 404
}

class Pages {
    private val pages = ConcurrentHashMap<String, Page>()
    private val versions = AtomicLong() // one counter for all pages, so a number never comes back

    /** Null if the page exists already. */
    fun create(id: String, text: String): Page? {
        val page = Page(text, versions.incrementAndGet())
        return if (pages.putIfAbsent(id, page) == null) page else null
    }

    fun find(id: String): Page? = pages[id]

    fun save(id: String, text: String, seenVersion: Long): Saved {
        val old = pages[id] ?: return Saved.Missing
        if (old.version != seenVersion) return Saved.Changed
        val new = Page(text, versions.incrementAndGet())
        return if (pages.replace(id, old, new)) Saved.Ok(new) else Saved.Changed
    }

    fun delete(id: String, seenVersion: Long): Boolean {
        val old = pages[id] ?: return false
        return old.version == seenVersion && pages.remove(id, old)
    }
}
```

**Tested:** two savers with the same version, the repeated `PUT` after deleting, and after deleting and creating again. The last one goes wrong if the version starts at 1 for each page: then the old request fits the new page. A hash of the content as ETag has the same weakness.

**Remember**
- Require the version for everything people edit. HTTP 428 says that it is missing.
- For a single value that is counted, use the operation instead of the result: "add 5" and not "set to 105".
- 25.2 and 25.3 solve different problems. The ID recognizes my own repetition, the version recognizes other people's changes. An order needs the first, a document the second, a changed order both.
- With a version alone, a client that repeats its own successful change after a lost answer learns "changed" (tested), and the user sees a conflict with themselves. With a request ID it receives the first answer.

**Read:** ApiSec p. 506-509 | SQL form in [19.7](19-threads-and-coroutines.md#197-distributed-deadlocks)

## 25.4 Operations that take long

**Gist:** Do not let the client wait for minutes. Answer at once with an operation that can be looked up: export, report, video conversion, payment batch.

| Question | Recommendation |
|---|---|
| Answer to the request | HTTP 202 with the address of the operation |
| Where does it live | One place for all: `/operations/{id}`. Then it can be found again after the client has crashed |
| Status | `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED`. Not just `done: true` |
| Error of the operation | Inside the operation, with HTTP 200. An HTTP error means that the lookup failed |
| Progress | Numbers such as "1,200 of 5,000 rows" rather than percent |
| How does the client learn of the end | Asking with growing intervals. Or a webhook that says "look now", with asking as a fallback |
| Cancel | A request, not a guarantee. The operation may finish first |
| How long is it kept | State it in the response |

**Remember**
- Creating the operation needs a request ID ([25.2](#252-the-same-request-twice)). Otherwise every lost answer starts one more export.
- A list of all operations shows who does what. Everybody sees only their own. ApiPatterns ch. 10 does not mention this.
- The state has to survive a restart. For several steps see the saga in [23.2](23-workflows-and-events.md#232-a-saga-that-survives-a-crash).

**Read:** ApiPatterns ch. 10

## 25.5 Long lists

**Problem:** `offset=40&limit=20` counts from the start. If an entry is added at the top while somebody pages, one appears twice. If one is removed, another is skipped, which nobody notices. High offsets are slow, too.

**Solution:** Continue after the last entry seen. The sort order needs a unique last column:

```sql
SELECT id, created_at, title
FROM document
WHERE owner = :owner
  AND (created_at, id) < (:last_created_at, :last_id)
ORDER BY created_at DESC, id DESC
LIMIT :size
```

**Tested** with SQLite: with offset, a new entry gives one duplicate and a deleted one a gap. With this query neither happens.

**Remember**
- Pass position and filter to the client as a token whose content is not documented. Clients build on everything they can read.
- Check permissions on every page. The token says where to continue, not what may be seen. It may be altered or passed on.
- Always set a maximum size. An empty page is not necessarily the last one. Only a missing token is.
- Exact totals are expensive and outdated at once. Offer them only if somebody needs them.

**Read:** ApiPatterns ch. 21

## 25.6 Values in JSON

| Value | Trap | Better |
|---|---|---|
| Amounts, prices, measured values | JSON numbers become `double` in many languages. 0.1 + 0.2 is not 0.3, and 9007199254740993 arrives in JavaScript as ...992 (tested) | Text: `"amount": "1250.50"`, with `"currency": "CHF"` next to it |
| Large IDs | The same | Text, from the start |
| Point in time | Local time without an offset | `2027-01-02T13:46:00+01:00` or UTC |
| Date, such as a birthday or a value date | Sent as a point in time, shifts by a day | `2027-01-02`, without time |
| Units | `timeout: 30` | `timeoutSeconds: 30` |
| Fixed list of values | Old clients fail at a new value | Document that values may be added. The client needs a branch for "unknown" |
| Missing and `null` | Do they mean the same? | Decide and document. For changes see [17.13](17-kotlin-solutions.md#1713-partial-updates) |
| Error | Clients compare the text | Fixed code for programs, text for people. RFC 9457 defines a format |

**Read:** ApiPatterns ch. 5

## 25.7 Changing an API

What counts as a breaking change depends on the clients, not on the rule book (ApiPatterns p. 338-341).

| Change | Usually | But |
|---|---|---|
| New optional field in the request | Harmless | |
| New field in the answer | Harmless | Clients with strict checks, or with little memory |
| New value in a fixed list | Harmless to you | Breaks every client without a branch for it |
| New error for a request that succeeded so far | Breaking | Even if it was wrong before |
| Corrected calculation | A bug fix | Partners may have built on the old result |
| Same format, different meaning | Breaking | And nobody gets an error. The worst case |

**Remember**
- Partners in regulated industries want every change announced and voluntary. A young public API may change weekly. Both are right.
- Measure who still uses the old version before switching it off. This needs the identity of the client in every request.
- Contract tests between provider and client show breaks before the release, see MApiArch p. 34-42 and [7.4](07-api-design.md#74-contracts).

## 25.8 Tokens

| Means | Good for | Weakness |
|---|---|---|
| Session cookie | Own web application | Sent automatically, see [25.10](#2510-browsers) |
| Random token, looked up in a database | Most APIs. Can be revoked at once | One lookup per request |
| Signed token (JWT) | Many services that should not ask a central one each time | Cannot be taken back before it expires. Content is readable |
| API key | Identifying a program, counting usage | Lives for years, ends up in scripts and repositories. Says nothing about a user |
| Client certificate (mTLS) | Service to service, partners | Effort for issuing and renewing |
| Token bound to a key (mTLS, DPoP) | High protection: a stolen token is useless | Effort in the client |

**Random tokens:** store only the hash. Whoever reads the database cannot log in with it.

```kotlin
data class TokenEntry(val user: String, val validUntil: Instant)

class AccessTokens(private val now: () -> Instant) {
    private val random = SecureRandom()
    private val entries = ConcurrentHashMap<String, TokenEntry>() // hash of the token to entry, a table in reality

    /** The only moment at which the token itself is visible. */
    fun issue(user: String, validFor: Duration): String {
        require(validFor.isPositive()) { "Validity must be positive: $validFor" }
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))
        entries[sha256(token.toByteArray())] = TokenEntry(user, now().plusMillis(validFor.inWholeMilliseconds))
        return token
    }

    fun userOf(token: String): String? =
        entries[sha256(token.toByteArray())]?.takeIf { now() < it.validUntil }?.user

    fun revoke(token: String) {
        entries.remove(sha256(token.toByteArray()))
    }

    /** After a stolen password or device. */
    fun revokeAll(user: String) {
        entries.values.removeIf { it.user == user }
    }

    /** Called regularly by a job. */
    fun removeExpired() {
        entries.values.removeIf { now() >= it.validUntil }
    }
}
```

A fast hash is enough here because the token is random and long. Passwords need a slow one, such as Argon2 or scrypt.

**Signed tokens:** use a library, and check everything:

| Check | Otherwise |
|---|---|
| Algorithm belongs to the key on the server. Never take it from the token | The attacker chooses a weaker one (ApiSec p. 188-189) |
| Key only from your own list. Ignore keys and addresses inside the token | The attacker brings their own key |
| Issuer and audience | A token for the newsletter service opens the payment service |
| Expiry, with a small tolerance for clocks | Valid forever |
| Kind of token | An ID token is accepted as an access token |

**Remember**
- Revoking a signed token needs state on the server again: a list of blocked tokens, or short validity with renewal. If a token has to be revoked at once anyway, the random token is simpler.
- Anybody who can verify a token with a shared secret can also create one. Between several services use key pairs.
- Tokens do not belong into URLs and logs. A fixed prefix such as `myapp_` helps scanners to find them in repositories.

**Read:** ApiSec ch. 5, 6

## 25.9 OAuth 2

**Gist:** A user allows an application to do certain things in their name, without giving it the password. OpenID Connect adds: who is the user.

ApiSec ch. 7 explains it well, but is from 2020. [RFC 9700](https://www.rfc-editor.org/rfc/rfc9700.html) of January 2025 is the current recommendation:

| Topic | RFC 9700 |
|---|---|
| Flow for users | Authorization code. PKCE is mandatory for public clients and recommended for all others |
| Implicit flow | Should not be used any more |
| Password sent to the application | Must not be used |
| Redirect address | Compared exactly, no patterns |
| Access token | Few rights, for a certain receiver, and bound to the client if possible (mTLS or DPoP) |
| Refresh token of public clients | Bound to the client, or replaced at every use |
| Login of the client | With a key pair rather than a shared secret |

OAuth 2.1 is to combine these rules in one document, but is still a draft.

**Scope is not permission.** The scope says what the user has passed on to the application. The permission says what the user may do at all. Both have to be checked: a scope `documents.read` in the hands of a user without access to a document opens nothing. Checking only the scope is a common and serious mistake.

**Remember**
- OAuth is for passing on access. For two services of your own without a user, a client certificate or the client credentials flow is enough.
- Do not write an authorization server yourself.
- An application on a device or in a browser cannot keep a secret.

**Read:** ApiSec ch. 7, then RFC 9700

## 25.10 Browsers

Three rules that are often mixed up:

| Term | Protects against | Done by |
|---|---|---|
| Same-origin policy | A foreign page reads answers of your API | Browser, by default |
| CORS | Nothing. It **loosens** the rule above for named pages | Server allows, browser obeys |
| CSRF protection | A foreign page sends requests with the cookie of the user | Server |

**Remember**
- CORS does not keep anybody out who is not using a browser. It replaces neither login nor permission.
- Never return the received `Origin` unchecked while cookies are allowed. That permits everybody.
- With cookies: `Secure`, `HttpOnly`, `SameSite=Lax` or `Strict`, and a CSRF token or a check of the origin for everything that changes data.
- `SameSite` compares the registrable domain. A taken over `old-campaign.example.com` counts as the same site as `bank.example.com`.
- `GET` never changes anything. Nearly all protections assume this.
- A token in the storage of the browser can be read by every injected script. A cookie with `HttpOnly` cannot, but the script can still send requests. Preventing injection remains the main task.

**Read:** ApiSec ch. 4, 5

## 25.11 Calls on behalf of a user

**Problem:** The user calls the front end, the front end calls five services. In whose name? If the front end uses its own powerful account, anybody who tricks the front end gets its rights.

| Way | Good | Weak point |
|---|---|---|
| Pass the user name along | Simple. The service can check permissions | The front end can claim any user |
| Pass the user's token along | Proof of the user | Each service could use it anywhere. Long validity |
| Gateway replaces it by a short-lived signed token | Services check locally, the original never gets inside | Gateway becomes critical |
| Exchange for a token per target (RFC 8693) | Smallest rights | One more call, more effort |

**Remember**
- The service that owns the data checks the permission, for user **and** calling service. A check only at the front or at the gateway is missing for everybody who gets in another way.
- Both belong in the audit log: who wanted it, and which service asked. Also the attempts that were rejected, since they are the sign of an attack (ApiSec p. 82).
- "May call this function" is not enough. "May see **this** document" is the check that is forgotten most often: change the number in the address and read foreign data.

**Read:** ApiSec p. 428-435 | [24.2](24-security-and-recovery.md#242-least-privilege)

## 25.12 Access to exactly one thing

**Gist:** Instead of giving somebody an account or a broad right, give access to one document, for one action, for a short time. Examples: download link, invitation, upload of one photo, release of one payment.

```kotlin
/** Signs links such as "GET /documents/17, valid until 14:00". */
class SignedLinks(key: ByteArray, private val now: () -> Instant) {
    init { require(key.size >= 32) { "The key needs at least 32 bytes" } }

    private val key = key.copyOf()

    fun sign(method: String, path: String, validFor: Duration): String {
        require(validFor.isPositive()) { "Validity must be positive: $validFor" }
        val until = now().epochSecond + validFor.inWholeSeconds
        return "$until.${Base64.getUrlEncoder().withoutPadding().encodeToString(mac(method, path, until))}"
    }

    fun isValid(method: String, path: String, ticket: String): Boolean {
        val until = ticket.substringBefore('.').toLongOrNull() ?: return false
        val given = try {
            Base64.getUrlDecoder().decode(ticket.substringAfter('.', missingDelimiterValue = ""))
        } catch (e: IllegalArgumentException) {
            return false // not Base64
        }
        // isEqual takes the same time for every wrong value
        return MessageDigest.isEqual(given, mac(method, path, until)) && now().epochSecond < until
    }

    private fun mac(method: String, path: String, until: Long): ByteArray {
        require('\n' !in method && '\n' !in path) { "Line break in method or path" } // it separates the parts
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal("$method\n$path\n$until".toByteArray())
    }
}
```

**Tested:** other path, other method, extended time, expired, and damaged tickets.

**Remember**
- Whoever has the link has the access. It appears in histories, chats and logs. Keep the validity short, and for confidential content ask for the login as well.
- It can be used several times until it expires. For single use store the ID, as in [25.2](#252-the-same-request-twice).
- **One general right, one release per action:** an application may prepare payments for months, but each one needs a fresh confirmation by the user that covers amount and recipient. ApiSec (p. 328) shows this with macaroons, tokens that anybody can restrict further but nobody can extend. The idea works without them: the confirmation contains a fingerprint of exactly this payment, see [24.3](24-security-and-recovery.md#243-four-eyes). It suits deleting a project or publishing a release just as well.

**Read:** ApiSec ch. 9

## 25.13 Fetching foreign addresses

**Problem:** The API loads an address given by the caller: preview of a link, import from a URL, webhook target. The caller gives `http://169.254.169.254/` or `http://localhost:8080/admin`, and your server fetches it from the inside. Access data of cloud servers have been stolen like this (SSRF).

**Solutions, in this order**
1. List of permitted hosts, if at all possible.
2. Send such requests from a separate place that cannot reach the internal network, for example through a proxy.
3. Check the address, in addition:

```kotlin
/** Only addresses that are public. When in doubt false. */
fun isPublic(address: InetAddress): Boolean {
    val special = address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
        address.isSiteLocalAddress || address.isMulticastAddress
    if (special) return false
    val b = address.address.map { it.toInt() and 0xFF }
    return if (address is Inet6Address) {
        // Public addresses are in 2000::/3. Without 2002::/16 and 2001:0::/32, which contain IPv4 addresses
        b[0] in 0x20..0x3F && !(b[0] == 0x20 && b[1] == 0x02) && !(b[0] == 0x20 && b[1] == 0x01 && b[2] + b[3] == 0)
    } else {
        when (b[0]) {
            0 -> false
            100 -> b[1] !in 64..127 // shared address space of providers
            192 -> !(b[1] == 0 && (b[2] == 0 || b[2] == 2)) // the 2 is for examples in documents
            198 -> b[1] !in 18..19 && !(b[1] == 51 && b[2] == 100) // test networks and examples
            203 -> !(b[1] == 0 && b[2] == 113) // examples
            else -> b[0] < 240
        }
    }
}

/** The caller connects to one of these addresses and does not resolve the name again. */
fun publicAddressesOf(host: String): List<InetAddress> {
    val all = InetAddress.getAllByName(host).toList()
    require(all.all(::isPublic)) { "Host is not public: $host" }
    return all
}
```

**Tested:** 29 addresses, 24 to be rejected and 5 to be accepted. The check in ApiSec (p. 364) recognizes private IPv6 addresses only if they start with `fd00`. They start with `fc` or `fd` followed by random digits, so practically none of the real ones is recognized (tested with `fd12:3456:789a::1`).

**Remember**
- Name and address can change between check and use. Therefore connect to the checked address, and check again at every redirect. Simplest: do not follow redirects.
- Permit only `https`, a few ports, a maximum size and a time limit.
- Do not pass the answer or the error text on unfiltered. "Connection refused" and "timeout" already tell which internal servers exist.
- The best protection is on the other side: internal services that require a login.

**Read:** ApiSec p. 361-368

## 25.14 Webhooks and signed requests

**Problem:** Your address is public, so anybody can call it and claim "order 17 has been paid" or "the build was successful".

```kotlin
/** Checks calls that are signed with a shared secret. Several keys make changing them possible. */
class WebhookCheck(keys: List<ByteArray>, private val tolerance: Duration, private val now: () -> Instant) {
    init {
        require(keys.isNotEmpty() && keys.all { it.size >= 32 }) { "At least one key with 32 bytes is needed" }
        require(tolerance.isPositive()) { "Tolerance must be positive: $tolerance" }
    }

    private val keys = keys.map { it.copyOf() }

    /** [body] are the bytes as received, before any conversion. [sentAt] in seconds since 1970. */
    fun isGenuine(id: String, sentAt: Long, body: ByteArray, signature: ByteArray): Boolean {
        if ('.' in id) return false // it separates the parts
        if (sentAt !in now().epochSecond - tolerance.inWholeSeconds..now().epochSecond + tolerance.inWholeSeconds) {
            return false
        }
        return keys.any { MessageDigest.isEqual(signature, sign(it, id, sentAt, body)) }
    }

    companion object {
        fun sign(key: ByteArray, id: String, sentAt: Long, body: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            mac.update("$id.$sentAt.".toByteArray())
            return mac.doFinal(body)
        }
    }
}
```

**Tested:** changed body, changed ID, changed time, too old, from the future, and an old and a new key side by side.

**Remember**
- The time window limits repetition but does not prevent it. Store the ID, as in [25.2](#252-the-same-request-twice).
- Answer quickly and do the work afterwards: store the event, reply with 200, process it from the table. Otherwise the sender runs into its time limit and sends again.
- Events may arrive twice, late and in the wrong order. Often the best use is as a hint: on "order 17 changed", ask the API for the current state.
- **The receiver decides what has to be signed.** In ApiPatterns (p. 427-428) the request itself lists which parts are covered, and the check accepts any list. A signature that covers only the host name is then valid for every content (tested). The code there also damages the signature when reading it (tested).
- Sign the received bytes. JSON that was read and written again is no longer the same.
- A shared secret proves that one of two parties sent it. If a third party has to be convinced later, for example in a dispute over an order, a signature with a key pair is needed.
- There are standards: [RFC 9421](https://www.rfc-editor.org/rfc/rfc9421.html) for signatures of HTTP messages and [RFC 9530](https://www.rfc-editor.org/rfc/rfc9530.html) for the `Content-Digest` header, both from February 2024. They replace what ApiPatterns describes. [Standard Webhooks](https://www.standardwebhooks.com/) is a simpler agreement.
- When you are the sender: the target address comes from the customer, so [25.13](#2513-fetching-foreign-addresses) applies.

**Read:** ApiStyles ch. 9 | ApiPatterns ch. 30 for the reasons, not for the code

## 25.15 Limits

**Order of the checks:** limit by load, login, limit per client, audit entry, permission, content. The first must be cheap, because it has to withstand everybody.

| Limit | Protects against |
|---|---|
| Requests per client and period | One client uses up everything |
| Requests at the same time | Slow requests pile up |
| Size of body, list and page | One request fills the memory |
| Depth and cost of a query (GraphQL, search) | A small request with a huge answer |
| Attempts per account **and** per source | Guessing passwords |
| Money or quantity per day | Damage by a stolen token or a bug in the client |

**Remember**
- Reply with 429 and `Retry-After` in seconds. The client adds a random amount, otherwise all come back at the same second. It also needs an upper limit of its own, and must be able to read the second permitted format, a date. The client in ApiPatterns (p. 413) turns a date into "not a number" and would repeat at once (tested).
- Limits belong in the documentation, and the remaining amount into the response.
- Repeating is the task of the client, see [17.9](17-kotlin-solutions.md#179-retry-with-a-limit).

| Failure (terms from TDS p. 48-50) | Example | Client |
|---|---|---|
| Transient | Connection reset | Try again soon |
| Intermittent | Service restarts, overload | Growing intervals, then stop and report |
| Permanent | Expired certificate, 403, invalid content | Do not repeat. Somebody has to act |

**Read:** ApiSec p. 64-70 | ApiPatterns ch. 29 | ReleaseIt ch. 5

## 25.16 Checklist

- [ ] What kind of API is it, and who can be forced to update?
- [ ] What happens if the same request arrives twice at the same moment?
- [ ] Is the request ID stored in the same transaction as the effect?
- [ ] Is a change rejected if somebody else was faster?
- [ ] Can an old request bring back something that was deleted?
- [ ] Is every list limited, and does paging survive new entries?
- [ ] Are amounts and large numbers sent as text?
- [ ] Can a stolen token be revoked, and how soon does it take effect?
- [ ] Does the owner of the data check the permission for exactly this object?
- [ ] Is it tested what a user with a valid login may **not** see?
- [ ] Does the API fetch addresses that come from outside?
- [ ] Is the signature checked over the received bytes, and are repetitions recognized?
- [ ] What does the most expensive permitted request cost?

---

[Project](../README.md) | [Overview](README.md)
