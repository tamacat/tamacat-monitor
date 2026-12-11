package org.tamacat.monitor.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.tamacat.dao.PreparedSql;
import org.tamacat.sql.Database;
import org.tamacat.sql.SqlListener;
import org.tamacat.sql.dialect.SqlDialect;
import org.tamacat.sql.pool.ConnectionPool;
import org.tamacat.sql.pool.DriverConnectionFactory;
import org.tamacat.sql.pool.PoolConfig;
import org.tamacat.monitor.audit.AuditLog;
import org.tamacat.monitor.common.ConflictException;
import org.tamacat.monitor.common.NotFoundException;
import org.tamacat.monitor.common.ValidationException;
import org.tamacat.monitor.source.SourceConnector;
import org.tamacat.monitor.source.SourceConnectors;
import org.tamacat.monitor.store.migration.Migrator;
import org.tamacat.monitor.store.migration.MigratorTest;
import org.tamacat.monitor.tenant.TenantService.TenantInput;
import org.tamacat.monitor.user.Actor;

class TenantServiceTest {

	/** A source with two "groups" on source 1; source 2 is unreachable. */
	static final class FakeZabbix implements SourceConnector {
		final Map<String, String> groups = new java.util.HashMap<>(Map.of("10", "acme", "20", "globex"));

		@Override
		public String sourceType() {
			return TenantScope.ZABBIX;
		}

		@Override
		public Set<String> scopeTypes() {
			return Set.of(TenantScope.ZABBIX_HOSTGROUP);
		}

		@Override
		public List<Source> sources() {
			return List.of(new Source(1, "zbx1"), new Source(2, "zbx2"));
		}

		@Override
		public Optional<String> sourceName(long sourceId) {
			return sources().stream().filter(s -> s.sourceId() == sourceId).map(Source::name).findFirst();
		}

		@Override
		public String resolveName(long sourceId, String scopeType, String refId) {
			if (sourceId == 2) {
				throw ValidationException.of("scopes", "error.tenant.scopeSourceUnavailable");
			}
			if (sourceId != 1) {
				throw ValidationException.of("scopes", "error.tenant.scopeSource");
			}
			String name = groups.get(refId);
			if (name == null) {
				throw ValidationException.of("scopes", "error.tenant.scopeRef");
			}
			return name;
		}
	}

	private ConnectionPool pool;
	private Database db;
	private TenantService service;
	private final FakeZabbix zabbix = new FakeZabbix();
	private final Actor admin = new Actor(1, "admin", "127.0.0.1");

	@BeforeEach
	void setUp() {
		String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;MODE=MySQL;DATABASE_TO_LOWER=TRUE";
		pool = new ConnectionPool(PoolConfig.builder("tenants").maxSize(4).build(),
				new DriverConnectionFactory("org.h2.Driver", url, "sa", () -> "", null));
		db = new Database("tenants", pool, SqlDialect.MYSQL, Duration.ofSeconds(10), SqlListener.none());
		db.update(PreparedSql.of("create alias get_lock for \"" + MigratorTest.class.getName() + ".getLock\""));
		db.update(PreparedSql.of("create alias release_lock for \"" + MigratorTest.class.getName() + ".releaseLock\""));
		new Migrator(db, getClass().getClassLoader()).migrate();
		Clock clock = Clock.fixed(Instant.parse("2026-12-11T00:00:00Z"), ZoneOffset.UTC);
		service = new TenantService(db, new AuditLog(clock), clock, new SourceConnectors(List.of(zabbix)));
	}

	@AfterEach
	void tearDown() {
		pool.close();
	}

	private static TenantInput input(String code, String name) {
		return new TenantInput(code, name, null, TenantStatus.ACTIVE, null, null);
	}

	private int audits(String action) {
		return db.queryOne(PreparedSql.of("select count(*) from audit_log where target_type = 'tenant' and action = ?", action),
				r -> r.getInt(1)).orElse(0);
	}

	@Test
	void createUpdateDelete() {
		Tenant t = service.create(new TenantInput(" acme ", " ACME Corp ", "first customer", TenantStatus.ACTIVE, "Ops",
				"ops@example.com"), admin);
		assertEquals("acme", t.code());
		assertEquals("ACME Corp", t.name());
		assertEquals("ops@example.com", t.contactEmail());
		assertEquals(0, t.scopeCount());

		Tenant u = service.update(t.tenantId(), new TenantInput("ignored", "ACME", "", TenantStatus.SUSPENDED, "", ""), admin);
		assertEquals("acme", u.code(), "the code is fixed");
		assertEquals(TenantStatus.SUSPENDED, u.status());
		assertEquals(null, u.description());
		assertEquals(null, u.contactEmail());

		service.delete(t.tenantId(), admin);
		assertThrows(NotFoundException.class, () -> service.get(t.tenantId()));
		assertEquals(1, audits("create"));
		assertEquals(1, audits("update"));
		assertEquals(1, audits("delete"));
	}

	@Test
	void validationAndDuplicates() {
		service.create(input("acme", "ACME"), admin);
		assertEquals("error.tenant.duplicateCode",
				assertThrows(ConflictException.class, () -> service.create(input("acme", "Other"), admin)).messageKey());
		assertEquals("error.tenant.duplicateName",
				assertThrows(ConflictException.class, () -> service.create(input("acme2", "ACME"), admin)).messageKey());
		for (String bad : new String[] { "A", "Acme", "-acme", "acme_1", "a", "x".repeat(51) }) {
			var e = assertThrows(ValidationException.class, () -> service.create(input(bad, "N " + bad), admin), bad);
			assertEquals("error.tenant.code", e.fieldErrors().get("code"));
		}
		var e = assertThrows(ValidationException.class, () -> service.create(
				new TenantInput("ok-1", " ", null, null, null, "not-an-email"), admin));
		assertEquals(Set.of("name", "status", "contactEmail"), e.fieldErrors().keySet());
		Tenant other = service.create(input("globex", "Globex"), admin);
		assertThrows(ConflictException.class, () -> service.update(other.tenantId(), input(null, "ACME"), admin));
	}

	@Test
	void scopesAreCheckedInTheSourceAndStoredWithTheCurrentName() {
		Tenant t = service.create(input("acme", "ACME"), admin);
		List<TenantScope> saved = service.setScopes(t.tenantId(), List.of(
				TenantScope.zabbixHostGroup(1, 10, "old name", true),
				TenantScope.zabbixHostGroup(1, 10, "duplicate", false)), admin);
		assertEquals(1, saved.size(), "a range is kept once");
		assertEquals("acme", saved.get(0).refName());
		assertTrue(saved.get(0).includeSubgroups());
		assertEquals(1, service.get(t.tenantId()).scopeCount());

		assertEquals("error.tenant.scopeRef", assertThrows(ValidationException.class, () -> service.setScopes(t.tenantId(),
				List.of(TenantScope.zabbixHostGroup(1, 99, "x", false)), admin)).fieldErrors().get("scopes"));
		assertEquals("error.tenant.scopeSourceUnavailable", assertThrows(ValidationException.class,
				() -> service.setScopes(t.tenantId(), List.of(TenantScope.zabbixHostGroup(2, 10, "x", false)), admin))
				.fieldErrors().get("scopes"));
		assertEquals("error.tenant.scopeType", assertThrows(ValidationException.class, () -> service.setScopes(t.tenantId(),
				List.of(new TenantScope("AWS", 1, "AWS_ACCOUNT", "123", "x", false)), admin)).fieldErrors().get("scopes"));
		// a scope type paired with the wrong source type
		assertThrows(ValidationException.class, () -> service.setScopes(t.tenantId(),
				List.of(new TenantScope("AWS", 1, TenantScope.ZABBIX_HOSTGROUP, "10", "x", false)), admin));
		assertEquals(1, service.scopes(t.tenantId()).size(), "failed changes leave the ranges as they were");

		assertEquals(List.of(), service.setScopes(t.tenantId(), List.of(), admin));
		assertThrows(NotFoundException.class, () -> service.setScopes(999, List.of(), admin));
	}

	@Test
	void tenantsAreSeparate() {
		Tenant acme = service.create(input("acme", "ACME"), admin);
		Tenant globex = service.create(input("globex", "Globex"), admin);
		service.setScopes(acme.tenantId(), List.of(TenantScope.zabbixHostGroup(1, 10, null, false)), admin);
		service.setScopes(globex.tenantId(), List.of(TenantScope.zabbixHostGroup(1, 20, null, false)), admin);
		assertEquals(List.of("10"), service.scopes(acme.tenantId()).stream().map(TenantScope::refId).toList());
		assertEquals(List.of("20"), service.scopes(globex.tenantId()).stream().map(TenantScope::refId).toList());
		service.delete(acme.tenantId(), admin);
		assertEquals(1, service.scopes(globex.tenantId()).size(), "deleting a tenant leaves the others");
	}

	@Test
	void rangesOfADeletedSourceAreRemoved() {
		Tenant t = service.create(input("acme", "ACME"), admin);
		service.setScopes(t.tenantId(), List.of(TenantScope.zabbixHostGroup(1, 10, null, false),
				TenantScope.zabbixHostGroup(1, 20, null, false)), admin);
		assertEquals(2, new TenantRepository().deleteScopesOfSource(db, TenantScope.ZABBIX, 1));
		assertEquals(0, new TenantRepository().deleteScopesOfSource(db, "AWS", 1));
		assertTrue(service.scopes(t.tenantId()).isEmpty());
	}

	@Test
	void connectorsAreUniquePerType() {
		assertThrows(IllegalArgumentException.class, () -> new SourceConnectors(List.of(zabbix, new FakeZabbix())));
		var connectors = new SourceConnectors(List.of(zabbix));
		assertEquals(Optional.of(zabbix), connectors.byScopeType(TenantScope.ZABBIX_HOSTGROUP));
		assertTrue(connectors.byScopeType("AWS_ACCOUNT").isEmpty());
	}
}
