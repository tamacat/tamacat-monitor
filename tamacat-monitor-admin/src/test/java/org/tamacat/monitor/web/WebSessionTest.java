package org.tamacat.monitor.web;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.Test;
import org.tamacat.monitor.web.WebSession.Ceremony;
import org.tamacat.monitor.web.session.SessionTokens;
import org.tamacat.monitor.web.session.SessionTokensTest;

/** WebSession over the signed cookies, as a browser sees it, with requests served by two nodes. */
class WebSessionTest {

	static final long T0 = 1_800_000_000L;

	private final SessionTokensTest.Keys keys = new SessionTokensTest.Keys();
	private final SessionTokens nodeA = new SessionTokens(SessionTokensTest.cipher(1), keys, Duration.ofMinutes(30),
			Duration.ofHours(12), true);
	private final SessionTokens nodeB = new SessionTokens(SessionTokensTest.cipher(1), keys, Duration.ofMinutes(30),
			Duration.ofHours(12), true);

	/** A browser: its cookies, and the Set-Cookie headers of the last response. */
	static final class Browser {
		final Map<String, String> cookies = new LinkedHashMap<>();
		List<String> lastSetCookies = List.of();
	}

	/** Runs one request on a node at a time and applies the Set-Cookie headers to the browser. */
	private void request(Browser b, SessionTokens node, long now, Consumer<HttpServletRequest> handler) {
		Map<String, Object> attributes = new HashMap<>();
		List<String> setCookies = new ArrayList<>();
		HttpServletRequest req = (HttpServletRequest) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { HttpServletRequest.class }, (p, m, args) -> switch (m.getName()) {
					case "getCookies" -> b.cookies.isEmpty() ? null
							: b.cookies.entrySet().stream().map(e -> new Cookie(e.getKey(), e.getValue())).toArray(Cookie[]::new);
					case "getContextPath" -> "/monitor";
					case "getAttribute" -> attributes.get((String) args[0]);
					case "setAttribute" -> attributes.put((String) args[0], args[1]);
					default -> throw new UnsupportedOperationException(m.getName());
				});
		HttpServletResponse res = (HttpServletResponse) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { HttpServletResponse.class }, (p, m, args) -> {
					if (m.getName().equals("addHeader") && "Set-Cookie".equals(args[0])) {
						return setCookies.add((String) args[1]);
					}
					throw new UnsupportedOperationException(m.getName());
				});
		WebSession.bind(req, res, node, now);
		handler.accept(req);
		for (String h : setCookies) {
			assertTrue(h.contains("; Path=/monitor; HttpOnly; SameSite=Strict; Secure"), h);
			String[] nv = h.substring(0, h.indexOf(';')).split("=", 2);
			if (nv[1].isEmpty()) {
				b.cookies.remove(nv[0]);
			} else {
				b.cookies.put(nv[0], nv[1]);
			}
		}
		b.lastSetCookies = setCookies;
	}

	private String csrf(Browser b, SessionTokens node, long now) {
		String[] t = new String[1];
		request(b, node, now, req -> t[0] = WebSession.csrfToken(req));
		return t[0];
	}

	private Long userId(Browser b, SessionTokens node, long now) {
		Long[] id = new Long[1];
		request(b, node, now, req -> id[0] = WebSession.userId(req));
		return id[0];
	}

	@Test
	void signInOnOneNodeIsValidOnTheOther() {
		Browser b = new Browser();
		String loginCsrf = csrf(b, nodeA, T0);
		request(b, nodeB, T0, req -> assertTrue(WebSession.csrfMatches(req, loginCsrf)));
		request(b, nodeA, T0 + 1, req -> WebSession.login(req, 7));
		assertEquals(7L, userId(b, nodeB, T0 + 2));
		String csrf = csrf(b, nodeA, T0 + 3);
		assertNotEquals(loginCsrf, csrf, "new CSRF token at sign-in");
		request(b, nodeB, T0 + 4, req -> {
			assertTrue(WebSession.csrfMatches(req, csrf));
			assertFalse(WebSession.csrfMatches(req, loginCsrf));
			assertFalse(WebSession.csrfMatches(req, null));
		});
		assertTrue(b.lastSetCookies.isEmpty(), "no Set-Cookie on every request");
	}

	@Test
	void sessionSlidesWhileActiveAndEndsWhenIdle() {
		Browser b = new Browser();
		request(b, nodeA, T0, req -> WebSession.login(req, 7));
		String csrf = csrf(b, nodeA, T0);
		assertEquals(7L, userId(b, nodeB, T0 + 25 * 60));
		assertEquals(1, b.lastSetCookies.size(), "re-issued");
		assertEquals(7L, userId(b, nodeA, T0 + 50 * 60), "25 minutes after the re-issue");
		assertEquals(csrf, csrf(b, nodeB, T0 + 51 * 60), "the CSRF token survives re-issues");
		assertNull(userId(b, nodeB, T0 + 90 * 60), "idle for more than 30 minutes");
		assertFalse(b.cookies.containsKey(SessionTokens.SESSION_COOKIE), "the stale cookie is removed");
	}

	@Test
	void logoutKeyRotationEndsEveryBrowserOfTheUser() {
		Browser pc = new Browser();
		Browser phone = new Browser();
		Browser other = new Browser();
		request(pc, nodeA, T0, req -> WebSession.login(req, 7));
		request(phone, nodeB, T0, req -> WebSession.login(req, 7));
		request(other, nodeB, T0, req -> WebSession.login(req, 8));
		byte[] key = keys.find(7).orElseThrow();
		assertArrayEquals(key, keys.find(7).orElseThrow(), "a second sign-in keeps the user's key");

		// POST /api/logout on the PC: UserService.signOutEverywhere replaces the key, WebSession clears the cookies
		request(pc, nodeA, T0 + 5, req -> {
			assertEquals(7L, WebSession.userId(req)); // read by the filters
			keys.rotate(7);
			WebSession.logout(req);
		});
		assertTrue(pc.cookies.isEmpty());
		assertNull(userId(phone, nodeA, T0 + 6), "the phone is signed out too");
		assertEquals(8L, userId(other, nodeA, T0 + 6), "other users are not affected");
	}

	@Test
	void passwordChangeKeepsThisSessionOnly() {
		Browser pc = new Browser();
		Browser phone = new Browser();
		request(pc, nodeA, T0, req -> WebSession.login(req, 7));
		request(phone, nodeA, T0, req -> WebSession.login(req, 7));
		request(pc, nodeB, T0 + 10, req -> {
			assertEquals(7L, WebSession.userId(req)); // CsrfFilter / AuthFilter read the session first
			keys.rotate(7); // UserService.changeOwnPassword
			WebSession.reissue(req);
		});
		assertEquals(7L, userId(pc, nodeA, T0 + 11));
		assertNull(userId(phone, nodeA, T0 + 11));
	}

	@Test
	void secondFactorStepAndChallengesSurviveNodeChanges() {
		Browser b = new Browser();
		csrf(b, nodeA, T0);
		request(b, nodeA, T0, req -> WebSession.startMfa(req, 7, T0));
		assertNull(userId(b, nodeB, T0 + 1), "not signed in before the second step");
		request(b, nodeB, T0 + 2, req -> {
			assertEquals(7L, WebSession.pendingMfa(req, T0 + 2));
			WebSession.mfaFailed(req);
			WebSession.setChallenge(req, Ceremony.SECOND_FACTOR, new byte[] { 1, 2, 3 }, T0 + 2);
		});
		request(b, nodeA, T0 + 3, req -> {
			assertArrayEquals(new byte[] { 1, 2, 3 }, WebSession.takeChallenge(req, Ceremony.SECOND_FACTOR, T0 + 3));
			assertNull(WebSession.takeChallenge(req, Ceremony.SECOND_FACTOR, T0 + 3), "removed when used");
			WebSession.login(req, 7);
		});
		request(b, nodeB, T0 + 4, req -> assertNull(WebSession.pendingMfa(req, T0 + 4), "cleared at sign-in"));
		assertEquals(7L, userId(b, nodeB, T0 + 4));
	}

	@Test
	void secondStepExpiresAndAllowsFiveWrongCodes() {
		Browser b = new Browser();
		request(b, nodeA, T0, req -> WebSession.startMfa(req, 7, T0));
		for (int i = 0; i < 5; i++) {
			request(b, nodeA, T0 + i, req -> {
				assertEquals(7L, WebSession.pendingMfa(req, T0));
				WebSession.mfaFailed(req);
			});
		}
		request(b, nodeB, T0 + 6, req -> assertNull(WebSession.pendingMfa(req, T0 + 6)));

		Browser late = new Browser();
		request(late, nodeA, T0, req -> WebSession.startMfa(req, 7, T0));
		request(late, nodeA, T0 + 299, req -> assertEquals(7L, WebSession.pendingMfa(req, T0 + 299)));
		request(late, nodeA, T0 + 301, req -> assertNull(WebSession.pendingMfa(req, T0 + 301)));
	}

	@Test
	void setupStateIsBoundToTheSignedInUser() {
		Browser b = new Browser();
		request(b, nodeA, T0, req -> {
			WebSession.login(req, 7);
		});
		request(b, nodeB, T0 + 1, req -> {
			WebSession.setMfaSetup(req, "JBSWY3DPEHPK3PXP");
			WebSession.setChallenge(req, Ceremony.REGISTER, new byte[] { 9 }, T0 + 1);
		});
		String flow = b.cookies.get(SessionTokens.FLOW_COOKIE);

		Browser attacker = new Browser(); // another user who got hold of the flow cookie
		request(attacker, nodeA, T0, req -> WebSession.login(req, 8));
		attacker.cookies.put(SessionTokens.FLOW_COOKIE, flow);
		request(attacker, nodeA, T0 + 2, req -> {
			assertNull(WebSession.mfaSetup(req));
			assertNull(WebSession.takeChallenge(req, Ceremony.REGISTER, T0 + 2));
		});

		request(b, nodeA, T0 + 2, req -> {
			assertEquals("JBSWY3DPEHPK3PXP", WebSession.mfaSetup(req));
			assertArrayEquals(new byte[] { 9 }, WebSession.takeChallenge(req, Ceremony.REGISTER, T0 + 2));
			WebSession.clearMfaSetup(req);
		});
		assertFalse(b.cookies.containsKey(SessionTokens.FLOW_COOKIE), "an empty flow cookie is removed");
	}
}
