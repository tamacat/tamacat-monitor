package org.tamacat.monitor.web;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.tamacat.monitor.user.Actor;
import org.tamacat.monitor.user.User;
import org.tamacat.monitor.user.UserService;
import org.tamacat.monitor.web.session.SessionTokens;
import org.tamacat.monitor.web.session.SessionTokens.Challenge;
import org.tamacat.monitor.web.session.SessionTokens.Flow;
import org.tamacat.monitor.web.session.SessionTokens.Session;

/**
 * The session of a request, kept in signed cookies instead of server memory (see {@link SessionTokens}):
 * the signed-in user id and the CSRF token, plus the short-lived state of sign-in and setup steps.
 * The user record itself is reloaded from the central DB on each request (see AuthFilter), so role
 * changes, disabling and locking take effect immediately.
 * <p>
 * {@link org.tamacat.monitor.web.filter.SessionFilter} binds the request; the cookies are read on first
 * use and every change is sent back at once as a Set-Cookie header (all changes happen before the
 * response body is written).
 */
public final class WebSession {

	/** Request attribute set by AuthFilter. */
	public static final String CURRENT_USER = "tmon.currentUser";
	private static final String CONTEXT = "tmon.session";

	private static final SecureRandom RANDOM = new SecureRandom();

	/** Time to enter the code after the password. */
	static final long MFA_PENDING_SECONDS = 300;
	/** Wrong codes per password entry; then the password is asked again. */
	static final int MFA_MAX_ATTEMPTS = 5;

	/** Purposes of a WebAuthn challenge. */
	public enum Ceremony {
		REGISTER, LOGIN, SECOND_FACTOR
	}

	private static final class Context {
		final HttpServletRequest req;
		final HttpServletResponse res;
		final SessionTokens tokens;
		final long now;
		boolean sessionLoaded;
		Session session;
		Flow flow;

		Context(HttpServletRequest req, HttpServletResponse res, SessionTokens tokens, long now) {
			this.req = req;
			this.res = res;
			this.tokens = tokens;
			this.now = now;
		}
	}

	private WebSession() {
	}

	/** Binds the request to the session tokens (SessionFilter). Nothing is read until first use. */
	public static void bind(HttpServletRequest req, HttpServletResponse res, SessionTokens tokens, long nowEpochSecond) {
		req.setAttribute(CONTEXT, new Context(req, res, tokens, nowEpochSecond));
	}

	private static Context context(HttpServletRequest req) {
		if (req.getAttribute(CONTEXT) instanceof Context c) {
			return c;
		}
		throw new IllegalStateException("request is not bound to a session (SessionFilter)");
	}

	private static Session session(Context c) {
		if (!c.sessionLoaded) {
			c.sessionLoaded = true;
			String token = cookie(c.req, SessionTokens.SESSION_COOKIE);
			c.session = c.tokens.readSession(token, c.now);
			if (c.session == null && token != null) {
				clearCookie(c, SessionTokens.SESSION_COOKIE); // expired, signed out elsewhere or tampered
			} else if (c.tokens.needsRefresh(c.session, c.now)) {
				saveSession(c); // sliding idle timeout
			}
		}
		return c.session;
	}

	private static Flow flow(Context c) {
		if (c.flow == null) {
			c.flow = c.tokens.readFlow(cookie(c.req, SessionTokens.FLOW_COOKIE), c.now);
		}
		return c.flow;
	}

	/** The user loaded by AuthFilter for this request, or null. */
	public static User currentUser(HttpServletRequest req) {
		return req.getAttribute(CURRENT_USER) instanceof User u ? u : null;
	}

	/** The signed-in user id of the session cookie (not yet checked against the DB), or null. */
	public static Long userId(HttpServletRequest req) {
		Session s = session(context(req));
		return s != null && s.signedIn() ? s.userId() : null;
	}

	/** Starts an authenticated session: new token (fixation protection) and new CSRF token. */
	public static void login(HttpServletRequest req, long userId) {
		Context c = context(req);
		c.tokens.prepareSignIn(userId);
		session(c);
		c.session = new Session(userId, newToken(), c.now, c.now);
		saveSession(c);
		Flow f = flow(c);
		f.mfaUser = null;
		f.challenges.clear();
		saveFlow(c);
	}

	/** Sends a new token for the signed-in user, e.g. after the session key was replaced (password change). */
	public static void reissue(HttpServletRequest req) {
		Context c = context(req);
		if (session(c) != null && c.session.signedIn()) {
			saveSession(c);
		}
	}

	/** Removes the session cookies of this browser. Signing out other sessions is UserService.signOutEverywhere. */
	public static void logout(HttpServletRequest req) {
		Context c = context(req);
		session(c);
		c.session = null;
		c.flow = new Flow();
		clearCookie(c, SessionTokens.SESSION_COOKIE);
		clearCookie(c, SessionTokens.FLOW_COOKIE);
	}

	// ---- second login step (T-602): the password was right, the TOTP / recovery code is still due ----

	/** Remembers the user whose password was right; the session stays unauthenticated. */
	public static void startMfa(HttpServletRequest req, long userId, long nowEpochSecond) {
		Context c = context(req);
		Session s = session(c);
		if (s != null && s.signedIn()) {
			c.session = new Session(null, s.csrf(), 0, c.now);
			saveSession(c);
		}
		Flow f = flow(c);
		f.mfaUser = userId;
		f.mfaSince = nowEpochSecond;
		f.mfaAttempts = 0;
		saveFlow(c);
	}

	/** The user waiting for the second step, or null (none, expired or too many attempts). */
	public static Long pendingMfa(HttpServletRequest req, long nowEpochSecond) {
		Context c = context(req);
		Flow f = flow(c);
		if (f.mfaUser == null) {
			return null;
		}
		if (nowEpochSecond - f.mfaSince > MFA_PENDING_SECONDS || f.mfaAttempts >= MFA_MAX_ATTEMPTS) {
			clearMfa(req);
			return null;
		}
		return f.mfaUser;
	}

	/** Counts a wrong code; after the maximum the password is asked again. */
	public static void mfaFailed(HttpServletRequest req) {
		Context c = context(req);
		Flow f = flow(c);
		if (f.mfaUser != null) {
			f.mfaAttempts++;
			saveFlow(c);
		}
	}

	public static void clearMfa(HttpServletRequest req) {
		Context c = context(req);
		Flow f = flow(c);
		if (f.mfaUser != null) {
			f.mfaUser = null;
			saveFlow(c);
		}
	}

	/** The TOTP secret being set up on the account page (kept, encrypted, until confirmed with a code). */
	public static void setMfaSetup(HttpServletRequest req, String secret) {
		Context c = context(req);
		long userId = Objects.requireNonNull(userId(req), "signed-in user");
		Flow f = flow(c);
		f.setupUser = userId;
		f.setupSealed = c.tokens.sealSetup(userId, secret);
		saveFlow(c);
	}

	public static String mfaSetup(HttpServletRequest req) {
		Context c = context(req);
		Long userId = userId(req);
		Flow f = flow(c);
		return userId != null && userId.equals(f.setupUser) ? c.tokens.openSetup(userId, f.setupSealed) : null;
	}

	public static void clearMfaSetup(HttpServletRequest req) {
		Context c = context(req);
		Flow f = flow(c);
		if (f.setupUser != null) {
			f.setupUser = null;
			f.setupSealed = null;
			saveFlow(c);
		}
	}

	// ---- WebAuthn challenges (T-801): one per purpose, removed when used, valid for 5 minutes ----

	public static void setChallenge(HttpServletRequest req, Ceremony ceremony, byte[] challenge, long nowEpochSecond) {
		Context c = context(req);
		flow(c).challenges.put(ceremony.name(),
				new Challenge(userId(req), Base64.getUrlEncoder().withoutPadding().encodeToString(challenge), nowEpochSecond));
		saveFlow(c);
	}

	/** The challenge of the ceremony, removed (null when none, expired or issued to another user). */
	public static byte[] takeChallenge(HttpServletRequest req, Ceremony ceremony, long nowEpochSecond) {
		Context c = context(req);
		Challenge ch = flow(c).challenges.remove(ceremony.name());
		if (ch == null) {
			return null;
		}
		saveFlow(c);
		if (nowEpochSecond - ch.since() > SessionTokens.FLOW_SECONDS || !Objects.equals(ch.userId(), userId(req))) {
			return null;
		}
		try {
			return Base64.getUrlDecoder().decode(ch.value());
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	// ---- CSRF ----

	/** The CSRF token of the session, created when missing (also for the anonymous login page). */
	public static String csrfToken(HttpServletRequest req) {
		Context c = context(req);
		if (session(c) == null) {
			c.session = new Session(null, newToken(), 0, c.now);
			saveSession(c);
		}
		return c.session.csrf();
	}

	public static boolean csrfMatches(HttpServletRequest req, String presented) {
		Session s = session(context(req));
		if (s == null || presented == null) {
			return false;
		}
		return MessageDigest.isEqual(s.csrf().getBytes(StandardCharsets.US_ASCII), presented.getBytes(StandardCharsets.US_ASCII));
	}

	// ---- cookies ----

	private static void saveSession(Context c) {
		String token = c.session == null ? null : c.tokens.writeSession(c.session, c.now);
		if (token == null) {
			c.session = null;
			clearCookie(c, SessionTokens.SESSION_COOKIE);
		} else {
			setCookie(c, SessionTokens.SESSION_COOKIE, token, -1);
		}
	}

	private static void saveFlow(Context c) {
		if (c.flow.isEmpty()) {
			if (cookie(c.req, SessionTokens.FLOW_COOKIE) != null) {
				clearCookie(c, SessionTokens.FLOW_COOKIE);
			}
		} else {
			setCookie(c, SessionTokens.FLOW_COOKIE, c.tokens.writeFlow(c.flow, c.now), SessionTokens.FLOW_SECONDS);
		}
	}

	private static void clearCookie(Context c, String name) {
		setCookie(c, name, "", 0);
	}

	/** Set-Cookie with HttpOnly, SameSite=Strict and (unless disabled for development) Secure. */
	private static void setCookie(Context c, String name, String value, long maxAge) {
		String path = c.req.getContextPath().isEmpty() ? "/" : c.req.getContextPath();
		StringBuilder sb = new StringBuilder(name).append('=').append(value).append("; Path=").append(path)
				.append("; HttpOnly; SameSite=Strict");
		if (c.tokens.cookieSecure()) {
			sb.append("; Secure");
		}
		if (maxAge >= 0) {
			sb.append("; Max-Age=").append(maxAge);
		}
		c.res.addHeader("Set-Cookie", sb.toString());
	}

	private static String cookie(HttpServletRequest req, String name) {
		Cookie[] cookies = req.getCookies();
		if (cookies != null) {
			for (Cookie k : cookies) {
				if (k.getName().equals(name) && !k.getValue().isEmpty()) {
					return k.getValue();
				}
			}
		}
		return null;
	}

	private static String newToken() {
		byte[] b = new byte[32];
		RANDOM.nextBytes(b);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
	}

	/**
	 * Client address. X-Forwarded-For is trusted only from a loopback peer (a reverse proxy on the same
	 * host), and only its last entry: proxies append the address they saw, so earlier entries come from
	 * the client and could be forged (audit log, login throttling).
	 */
	public static String clientIp(HttpServletRequest req) {
		String remote = req.getRemoteAddr();
		if (remote != null && (remote.equals("127.0.0.1") || remote.equals("::1") || remote.equals("0:0:0:0:0:0:0:1"))) {
			String xff = req.getHeader("X-Forwarded-For");
			if (xff != null && !xff.isBlank()) {
				String[] hops = xff.split(",");
				String last = hops[hops.length - 1].strip();
				if (last.length() <= 45 && last.matches("[0-9A-Fa-f:.]+")) {
					return last;
				}
			}
		}
		return remote;
	}

	public static Actor actor(HttpServletRequest req) {
		User u = currentUser(req);
		return u == null ? new Actor(0, null, clientIp(req)) : new Actor(u.userId(), u.loginId(), clientIp(req));
	}

	/** User preference, then Accept-Language, then English. */
	public static String locale(HttpServletRequest req) {
		User u = currentUser(req);
		if (u != null && UserService.LOCALES.contains(u.locale())) {
			return u.locale();
		}
		Locale l = req.getLocale();
		return l != null && l.getLanguage().equals("ja") ? "ja" : "en";
	}
}
