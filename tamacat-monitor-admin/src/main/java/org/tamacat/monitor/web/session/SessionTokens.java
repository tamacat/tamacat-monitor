package org.tamacat.monitor.web.session;

import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import jakarta.json.Json;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import org.tamacat.monitor.security.SecretCipher;

/**
 * Stateless sessions: the session is a signed token (JWT, HS256) in a cookie, so any node can serve
 * any request and nothing is stored per session on the server or in the DB.
 * <ul>
 * <li><b>Session cookie</b> ({@value #SESSION_COOKIE}): the user id, sign-in time, issue time and the
 * CSRF token. Signed with a key derived from the master key ({@code secret.key}) and the user's
 * {@code users.session_key}: replacing the session key (logout, password change or reset) makes every
 * token of the user invalid on every node at once. Before sign-in the cookie holds only a CSRF token
 * (signed with a key derived from the master key alone).</li>
 * <li><b>Idle timeout</b>: a token is valid for {@code session.timeout-minutes} after it was issued and
 * is re-issued at most once a minute while the user is active. <b>Absolute timeout</b>: a sign-in is
 * valid for at most {@code session.absolute-timeout-hours}.</li>
 * <li><b>Flow cookie</b> ({@value #FLOW_COOKIE}): short-lived state of a sign-in or setup step (the
 * user waiting for the second factor, WebAuthn challenges, the TOTP secret being set up), valid for 5
 * minutes. It is separate so that re-issuing the session cookie in parallel requests cannot drop it.
 * The TOTP secret is encrypted (AES-GCM), the rest is only signed.</li>
 * </ul>
 * Without server state, a challenge cannot be marked as used: within its 5 minutes, a captured
 * (cookie, assertion) pair could be replayed. Wrong second-factor codes count as login failures of the
 * account (lockout in the DB), which is the real limit; the per-step attempt count in the flow cookie
 * is a first, best-effort limit.
 */
public final class SessionTokens {

	public static final String SESSION_COOKIE = "TMONSESSION";
	public static final String FLOW_COOKIE = "TMONFLOW";
	/** A session token is re-issued (sliding idle timeout) when it is older than this. */
	static final long REFRESH_SECONDS = 60;
	/** Lifetime of the flow cookie and of each challenge / pending step in it. */
	public static final long FLOW_SECONDS = 300;
	/** Allowed clock difference between nodes. */
	static final long SKEW_SECONDS = 60;

	/** The per-user session keys in the central DB. */
	public interface SessionKeys {
		/** The user's key, or empty (no sign-in yet, or no such user). */
		Optional<byte[]> find(long userId);

		/** The user's key for a new sign-in, created when missing. */
		byte[] forSignIn(long userId);
	}

	/** Session cookie contents. {@code userId} is null before sign-in (CSRF token only). */
	public record Session(Long userId, String csrf, long authTime, long issuedAt) {
		public boolean signedIn() {
			return userId != null;
		}
	}

	/** A WebAuthn challenge (base64url) for a purpose; {@code userId} is the signed-in user, or null. */
	public record Challenge(Long userId, String value, long since) {
	}

	/** Flow cookie contents (mutable, written back after each change). */
	public static final class Flow {
		public Long mfaUser;
		public long mfaSince;
		public int mfaAttempts;
		public final Map<String, Challenge> challenges = new TreeMap<>();
		public Long setupUser;
		public String setupSealed;

		public boolean isEmpty() {
			return mfaUser == null && challenges.isEmpty() && setupUser == null;
		}
	}

	private final byte[] anonKey;
	private final byte[] userBase;
	private final byte[] flowKey;
	private final SecretCipher cipher;
	private final SessionKeys keys;
	private final long idleSeconds;
	private final long absoluteSeconds;
	private final boolean cookieSecure;

	public SessionTokens(SecretCipher cipher, SessionKeys keys, Duration idle, Duration absolute, boolean cookieSecure) {
		this.cipher = cipher;
		this.anonKey = cipher.derive("session.anonymous");
		this.userBase = cipher.derive("session.user");
		this.flowKey = cipher.derive("session.flow");
		this.keys = keys;
		this.idleSeconds = idle.toSeconds();
		this.absoluteSeconds = absolute.toSeconds();
		this.cookieSecure = cookieSecure;
	}

	/** Cookies get the Secure attribute (false only for plain-HTTP development). */
	public boolean cookieSecure() {
		return cookieSecure;
	}

	/** Prepares the user's session key for a new sign-in. */
	public void prepareSignIn(long userId) {
		keys.forSignIn(userId);
	}

	public long idleSeconds() {
		return idleSeconds;
	}

	// ---- session cookie ----

	/** The session of a cookie value, or null (none, bad signature, expired, session key replaced). */
	public Session readSession(String token, long now) {
		return Jwt.verify(token, c -> switch (str(c, "typ")) {
			case "user" -> userKey(num(c, "sub"));
			case "anon" -> anonKey;
			default -> null;
		}).map(c -> {
			long iat = num(c, "iat");
			if (num(c, "exp") <= now || iat > now + SKEW_SECONDS || str(c, "csrf").isEmpty()) {
				return null;
			}
			if ("user".equals(str(c, "typ"))) {
				long auth = num(c, "auth");
				return now - auth >= absoluteSeconds ? null : new Session(num(c, "sub"), str(c, "csrf"), auth, iat);
			}
			return new Session(null, str(c, "csrf"), 0, iat);
		}).orElse(null);
	}

	/** A signed token for the session, issued now; null when the user has no session key (sign-in again). */
	public String writeSession(Session s, long now) {
		JsonObjectBuilder c = Json.createObjectBuilder().add("iat", now).add("csrf", s.csrf());
		if (!s.signedIn()) {
			return Jwt.sign(c.add("typ", "anon").add("exp", now + absoluteSeconds).build(), anonKey);
		}
		byte[] key = userKey(s.userId());
		if (key == null) {
			return null;
		}
		long exp = Math.min(now + idleSeconds, s.authTime() + absoluteSeconds);
		return Jwt.sign(c.add("typ", "user").add("sub", s.userId()).add("auth", s.authTime()).add("exp", exp).build(), key);
	}

	/** True when the signed-in session should get a fresh token (sliding idle timeout). */
	public boolean needsRefresh(Session s, long now) {
		return s != null && s.signedIn() && now - s.issuedAt() >= REFRESH_SECONDS;
	}

	private byte[] userKey(long userId) {
		if (userId <= 0) {
			return null;
		}
		return keys.find(userId).map(k -> Jwt.hmac(userBase, userId + ":" + Base64.getEncoder().encodeToString(k))).orElse(null);
	}

	// ---- flow cookie ----

	public Flow readFlow(String token, long now) {
		Flow f = new Flow();
		Jwt.verify(token, c -> "flow".equals(str(c, "typ")) ? flowKey : null).filter(c -> num(c, "exp") > now).ifPresent(c -> {
			if (c.get("mfa") instanceof JsonObject m) {
				f.mfaUser = num(m, "uid");
				f.mfaSince = num(m, "since");
				f.mfaAttempts = (int) num(m, "n");
			}
			if (c.get("chal") instanceof JsonObject ch) {
				ch.forEach((purpose, v) -> {
					if (v instanceof JsonObject o) {
						long uid = num(o, "uid");
						f.challenges.put(purpose, new Challenge(uid > 0 ? uid : null, str(o, "v"), num(o, "t")));
					}
				});
			}
			if (c.get("setup") instanceof JsonObject s) {
				f.setupUser = num(s, "uid");
				f.setupSealed = str(s, "v");
			}
		});
		return f;
	}

	public String writeFlow(Flow f, long now) {
		JsonObjectBuilder c = Json.createObjectBuilder().add("typ", "flow").add("exp", now + FLOW_SECONDS);
		if (f.mfaUser != null) {
			c.add("mfa", Json.createObjectBuilder().add("uid", f.mfaUser).add("since", f.mfaSince).add("n", f.mfaAttempts));
		}
		if (!f.challenges.isEmpty()) {
			JsonObjectBuilder ch = Json.createObjectBuilder();
			f.challenges.forEach((purpose, v) -> ch.add(purpose, Json.createObjectBuilder()
					.add("uid", v.userId() == null ? 0 : v.userId()).add("v", v.value()).add("t", v.since())));
			c.add("chal", ch);
		}
		if (f.setupUser != null) {
			c.add("setup", Json.createObjectBuilder().add("uid", f.setupUser).add("v", f.setupSealed));
		}
		return Jwt.sign(c.build(), flowKey);
	}

	/** Encrypts the TOTP secret being set up, bound to the user. */
	public String sealSetup(long userId, String secret) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(cipher.encrypt(secret, "session.mfa-setup:" + userId));
	}

	public String openSetup(long userId, String sealed) {
		try {
			return cipher.decrypt(Base64.getUrlDecoder().decode(sealed), "session.mfa-setup:" + userId);
		} catch (RuntimeException e) {
			return null;
		}
	}

	// ---- claims ----

	private static String str(JsonObject o, String name) {
		return o.get(name) instanceof JsonString s ? s.getString() : "";
	}

	private static long num(JsonObject o, String name) {
		JsonValue v = o.get(name);
		return v instanceof JsonNumber n && n.isIntegral() ? n.longValue() : 0;
	}
}
