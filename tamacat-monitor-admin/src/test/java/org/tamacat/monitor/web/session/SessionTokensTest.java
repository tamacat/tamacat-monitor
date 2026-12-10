package org.tamacat.monitor.web.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import jakarta.json.Json;

import org.junit.jupiter.api.Test;
import org.tamacat.monitor.security.SecretCipher;
import org.tamacat.monitor.web.session.SessionTokens.Challenge;
import org.tamacat.monitor.web.session.SessionTokens.Flow;
import org.tamacat.monitor.web.session.SessionTokens.Session;

public class SessionTokensTest {

	static final long NOW = 1_800_000_000L;

	/** Session keys as the central DB would keep them. */
	public static final class Keys implements SessionTokens.SessionKeys {
		final Map<Long, byte[]> keys = new HashMap<>();
		private int next = 1;

		@Override
		public Optional<byte[]> find(long userId) {
			return Optional.ofNullable(keys.get(userId));
		}

		@Override
		public byte[] forSignIn(long userId) {
			return keys.containsKey(userId) ? keys.get(userId) : rotate(userId);
		}

		public byte[] rotate(long userId) {
			byte[] k = new byte[32];
			k[0] = (byte) next++;
			k[1] = (byte) userId;
			keys.put(userId, k);
			return k;
		}
	}

	public static SecretCipher cipher(int seed) {
		byte[] k = new byte[32];
		k[0] = (byte) seed;
		return new SecretCipher(k);
	}

	private final Keys keys = new Keys();
	/** Two nodes sharing the master key and the DB, as behind a load balancer. */
	private final SessionTokens nodeA = new SessionTokens(cipher(1), keys, Duration.ofMinutes(30), Duration.ofHours(12), true);
	private final SessionTokens nodeB = new SessionTokens(cipher(1), keys, Duration.ofMinutes(30), Duration.ofHours(12), true);

	private String signIn(long userId) {
		nodeA.prepareSignIn(userId);
		return nodeA.writeSession(new Session(userId, "csrf-" + userId, NOW, NOW), NOW);
	}

	@Test
	void anyNodeAcceptsTheTokenOfAnother() {
		Session s = nodeB.readSession(signIn(7), NOW + 10);
		assertNotNull(s);
		assertEquals(7L, s.userId());
		assertEquals("csrf-7", s.csrf());
		assertEquals(NOW, s.authTime());
	}

	@Test
	void replacingTheSessionKeySignsOutEveryTokenOfThatUserOnly() {
		String a1 = signIn(7);
		String a2 = signIn(7); // a second browser
		String other = signIn(8);
		keys.rotate(7); // logout or password change
		assertNull(nodeA.readSession(a1, NOW + 1));
		assertNull(nodeB.readSession(a2, NOW + 1));
		assertNotNull(nodeB.readSession(other, NOW + 1));
	}

	@Test
	void idleTimeoutSlidesWhileActiveAndAbsoluteTimeoutEnds() {
		String token = signIn(7);
		assertNull(nodeA.readSession(token, NOW + 30 * 60), "idle for 30 minutes");
		Session s = nodeA.readSession(token, NOW + 29 * 60);
		assertTrue(nodeA.needsRefresh(s, NOW + 29 * 60));
		assertFalse(nodeA.needsRefresh(nodeA.readSession(token, NOW + 59), NOW + 59), "re-issued at most once a minute");

		// active all day: re-issued every 20 minutes, until 12 hours after the sign-in
		long t = NOW;
		Session cur = s;
		while (t < NOW + 11 * 3600 + 40 * 60) {
			t += 20 * 60;
			cur = nodeA.readSession(token, t);
			assertNotNull(cur, "still active at " + (t - NOW));
			token = nodeA.writeSession(cur, t);
		}
		assertNotNull(nodeA.readSession(token, NOW + 12 * 3600 - 1));
		assertNull(nodeA.readSession(token, NOW + 12 * 3600), "absolute timeout");
	}

	@Test
	void rejectsTamperedForeignAndUnsignedTokens() {
		String token = signIn(7);
		String[] p = token.split("\\.");
		Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
		String forged = enc.encodeToString(Json.createObjectBuilder().add("typ", "user").add("sub", 1).add("iat", NOW)
				.add("auth", NOW).add("exp", NOW + 1800).add("csrf", "x").build().toString().getBytes(StandardCharsets.UTF_8));
		assertNull(nodeA.readSession(p[0] + "." + forged + "." + p[2], NOW), "claims changed, user 1 instead of 7");
		String none = enc.encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
		assertNull(nodeA.readSession(none + "." + p[1] + ".", NOW), "alg none");
		assertNull(nodeA.readSession(token + "x", NOW));
		assertNull(nodeA.readSession("garbage", NOW));
		assertNull(nodeA.readSession(null, NOW));

		SessionTokens otherMaster = new SessionTokens(cipher(2), keys, Duration.ofMinutes(30), Duration.ofHours(12), true);
		assertNull(otherMaster.readSession(token, NOW), "another installation's master key");
		assertNull(nodeA.readSession(nodeA.writeFlow(new Flow(), NOW), NOW), "a flow token is not a session");
	}

	@Test
	void anonymousSessionCarriesOnlyTheCsrfToken() {
		String token = nodeA.writeSession(new Session(null, "anon-csrf", 0, NOW), NOW);
		Session s = nodeB.readSession(token, NOW + 3600);
		assertFalse(s.signedIn());
		assertEquals("anon-csrf", s.csrf());
		assertFalse(nodeA.needsRefresh(s, NOW + 3600));
	}

	@Test
	void userWithoutSessionKeyGetsNoToken() {
		assertNull(nodeA.writeSession(new Session(9L, "c", NOW, NOW), NOW));
	}

	@Test
	void flowRoundTripAndExpiry() {
		Flow f = new Flow();
		f.mfaUser = 7L;
		f.mfaSince = NOW;
		f.mfaAttempts = 2;
		f.challenges.put("LOGIN", new Challenge(null, "AAEC", NOW));
		f.challenges.put("REGISTER", new Challenge(7L, "AwQF", NOW));
		f.setupUser = 7L;
		f.setupSealed = nodeA.sealSetup(7, "JBSWY3DPEHPK3PXP");
		String token = nodeA.writeFlow(f, NOW);

		Flow r = nodeB.readFlow(token, NOW + 299);
		assertEquals(7L, r.mfaUser);
		assertEquals(2, r.mfaAttempts);
		assertEquals(new Challenge(null, "AAEC", NOW), r.challenges.get("LOGIN"));
		assertEquals(new Challenge(7L, "AwQF", NOW), r.challenges.get("REGISTER"));
		assertEquals("JBSWY3DPEHPK3PXP", nodeB.openSetup(7, r.setupSealed));
		assertNull(nodeB.openSetup(8, r.setupSealed), "the secret is bound to the user");
		assertFalse(r.setupSealed.contains("JBSWY3DPEHPK3PXP"), "encrypted, not only signed");

		assertTrue(nodeA.readFlow(token, NOW + 300).isEmpty(), "valid for 5 minutes");
		assertTrue(nodeA.readFlow(signIn(7), NOW).isEmpty(), "a session token is not a flow");
	}
}
