package org.tamacat.monitor.zabbix.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.tamacat.dao.Page;
import org.tamacat.dao.PreparedSql;
import org.tamacat.sql.Database;
import org.tamacat.sql.SqlListener;
import org.tamacat.sql.dialect.SqlDialect;
import org.tamacat.sql.pool.ConnectionPool;
import org.tamacat.sql.pool.DriverConnectionFactory;
import org.tamacat.sql.pool.PoolConfig;
import org.tamacat.monitor.tenant.TenantScope;
import org.tamacat.monitor.user.Role;
import org.tamacat.monitor.user.User;
import org.tamacat.monitor.user.UserScope;
import org.tamacat.monitor.zabbix.HostGroupReader;
import org.tamacat.monitor.zabbix.ZabbixSchema;
import org.tamacat.monitor.zabbix.ZabbixVersion;
import org.tamacat.monitor.zabbix.reader.HostReader;
import org.tamacat.monitor.zabbix.reader.ProblemReader;

/**
 * Tenant isolation (P11): a tenant sees the hosts, host groups and problems of its own ranges and
 * nothing of another tenant's, through the same path the query service uses
 * ({@link Grants} -> {@link AccessResolver} -> the readers' SQL conditions).
 * <p>
 * Runs in CI on H2 with the subset of the Zabbix 6.0 tables these readers use; RealSchemaTest
 * covers the real schemas of 6.0 / 7.0 / 8.0.
 */
class TenantIsolationTest {

	private static final long SERVER = 1, OTHER_SERVER = 2;
	private static final long G_ACME = 1, G_ACME_WEB = 2, G_GLOBEX = 3, G_SHARED = 4;
	private static final long H_ACME_DB = 11, H_ACME_WEB = 12, H_GLOBEX = 21, H_SHARED = 31;

	private ConnectionPool pool;
	private Database db;
	private final ZabbixSchema schema = ZabbixSchema.of(ZabbixVersion.V6_0);
	private final Page page = Page.first(100);

	private final Grants acme = Grants.ofTenant("acme", List.of(TenantScope.zabbixHostGroup(SERVER, G_ACME, "acme", true)));
	private final Grants globex = Grants.ofTenant("globex", List.of(TenantScope.zabbixHostGroup(SERVER, G_GLOBEX, "globex", false)));

	@BeforeEach
	void setUp() {
		String url = "jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=VALUE";
		pool = new ConnectionPool(PoolConfig.builder("zbx").maxSize(2).build(),
				new DriverConnectionFactory("org.h2.Driver", url, "sa", () -> "", null));
		db = new Database("zbx", pool, SqlDialect.MYSQL, Duration.ofSeconds(10), SqlListener.none());
		for (String ddl : List.of(
				"create table hstgrp (groupid bigint primary key, name varchar(255) not null, type int default 0 not null)",
				"create table hosts (hostid bigint primary key, host varchar(128), name varchar(128), status int, flags int, "
						+ "maintenance_status int, proxy_hostid bigint, description varchar(255))",
				"create table hosts_groups (hostgroupid bigint primary key, hostid bigint, groupid bigint)",
				"create table interface (interfaceid bigint primary key, hostid bigint, type int, main int, ip varchar(64), "
						+ "dns varchar(255), useip int, port varchar(64), available int, error varchar(255))",
				"create table items (itemid bigint primary key, hostid bigint, flags int)",
				"create table functions (functionid bigint primary key, itemid bigint, triggerid bigint)",
				"create table problem (eventid bigint primary key, source int, object int, objectid bigint, r_eventid bigint, "
						+ "name varchar(2048), severity int, clock int, acknowledged int)",
				"create table event_suppress (event_suppressid bigint primary key, eventid bigint)",
				"create table host_tag (hosttagid bigint primary key, hostid bigint, tag varchar(255), value varchar(255))",
				"create table hosts_templates (hosttemplateid bigint primary key, hostid bigint, templateid bigint)")) {
			db.update(PreparedSql.of(ddl));
		}
		group(G_ACME, "acme");
		group(G_ACME_WEB, "acme/web");
		group(G_GLOBEX, "globex");
		group(G_SHARED, "shared");
		host(H_ACME_DB, "acme-db", G_ACME);
		host(H_ACME_WEB, "acme-web", G_ACME_WEB);
		host(H_GLOBEX, "globex-app", G_GLOBEX);
		// one host in two groups: in globex's range, not in acme's
		host(H_SHARED, "shared-lb", G_GLOBEX, G_SHARED);
		problem(1001, H_ACME_DB, "acme db down");
		problem(1002, H_ACME_WEB, "acme web slow");
		problem(2001, H_GLOBEX, "globex app error");
		problem(3001, H_SHARED, "shared lb degraded");
	}

	@AfterEach
	void tearDown() {
		pool.close();
	}

	private void group(long id, String name) {
		db.update(PreparedSql.of("insert into hstgrp (groupid, name) values (?, ?)", id, name));
	}

	private void host(long id, String name, long... groups) {
		db.update(PreparedSql.of("insert into hosts (hostid, host, name, status, flags, maintenance_status) "
				+ "values (?, ?, ?, 0, 0, 0)", id, name, name));
		for (long g : groups) {
			db.update(PreparedSql.of("insert into hosts_groups (hostgroupid, hostid, groupid) values (?, ?, ?)",
					id * 100 + g, id, g));
		}
		db.update(PreparedSql.of("insert into items (itemid, hostid, flags) values (?, ?, 0)", id, id));
	}

	private void problem(long eventId, long hostId, String name) {
		db.update(PreparedSql.of("insert into functions (functionid, itemid, triggerid) values (?, ?, ?)", eventId, hostId,
				eventId));
		db.update(PreparedSql.of("insert into problem (eventid, source, object, objectid, name, severity, clock, acknowledged) "
				+ "values (?, 0, 0, ?, ?, 4, 1700000000, 0)", eventId, eventId, name));
	}

	private Set<String> hosts(Grants g) {
		return new HostReader(schema).search(db, AccessResolver.resolve(g, SERVER, db),
				new HostReader.HostQuery(null, null, null, page)).stream().map(HostReader.HostSummary::host)
				.collect(Collectors.toSet());
	}

	private Set<String> problems(Grants g) {
		return new ProblemReader().search(db, AccessResolver.resolve(g, SERVER, db),
				new ProblemReader.ProblemQuery(null, null, null, null, page)).stream().map(ProblemReader.ProblemRow::name)
				.collect(Collectors.toSet());
	}

	private Set<String> groups(Grants g) {
		return new HostGroupReader(schema).search(db, AccessResolver.resolve(g, SERVER, db), null, page).stream()
				.map(HostGroupReader.HostGroupSummary::name).collect(Collectors.toSet());
	}

	@Test
	void eachTenantSeesOnlyItsOwnRanges() {
		assertEquals(Set.of("acme-db", "acme-web"), hosts(acme), "acme with its subgroup");
		assertEquals(Set.of("globex-app", "shared-lb"), hosts(globex));
		assertEquals(Set.of("acme db down", "acme web slow"), problems(acme));
		assertEquals(Set.of("globex app error", "shared lb degraded"), problems(globex));
		assertEquals(Set.of("acme", "acme/web"), groups(acme));
		assertEquals(Set.of("globex"), groups(globex));
	}

	@Test
	void anotherTenantsHostCannotBeOpenedById() {
		HostReader r = new HostReader(schema);
		assertTrue(r.get(db, AccessResolver.resolve(acme, SERVER, db), H_ACME_DB).isPresent());
		assertTrue(r.get(db, AccessResolver.resolve(acme, SERVER, db), H_GLOBEX).isEmpty());
		assertTrue(r.get(db, AccessResolver.resolve(acme, SERVER, db), H_SHARED).isEmpty());
		assertTrue(r.get(db, AccessResolver.resolve(globex, SERVER, db), H_ACME_WEB).isEmpty());
		assertTrue(new HostGroupReader(schema).get(db, AccessResolver.resolve(globex, SERVER, db), G_ACME).isEmpty());
		// filtering by another tenant's host does not widen the scope
		assertTrue(new ProblemReader().search(db, AccessResolver.resolve(globex, SERVER, db),
				new ProblemReader.ProblemQuery(null, null, H_ACME_DB, null, page)).isEmpty());
	}

	@Test
	void subgroupsOnlyWhenRequested() {
		Grants exact = Grants.ofTenant("acme", List.of(TenantScope.zabbixHostGroup(SERVER, G_ACME, "acme", false)));
		assertEquals(Set.of("acme-db"), hosts(exact));
		// a group renamed into the prefix later is covered (resolved by the current name), like user scopes
		db.update(PreparedSql.of("update hstgrp set name = 'acme/shared' where groupid = ?", G_SHARED));
		assertEquals(Set.of("acme-db", "acme-web", "shared-lb"), hosts(acme));
	}

	@Test
	void nothingWithoutRangesOrOnOtherServers() {
		Grants none = Grants.ofTenant("empty", List.of());
		assertTrue(hosts(none).isEmpty());
		assertTrue(problems(none).isEmpty());
		assertTrue(groups(none).isEmpty());
		assertFalse(AccessResolver.canAccess(none, SERVER));

		Grants elsewhere = Grants.ofTenant("elsewhere", List.of(TenantScope.zabbixHostGroup(OTHER_SERVER, G_ACME, "acme", true)));
		assertTrue(AccessResolver.canAccess(elsewhere, OTHER_SERVER));
		assertFalse(AccessResolver.canAccess(elsewhere, SERVER));
		assertTrue(hosts(elsewhere).isEmpty(), "same group id on another server");

		// ranges of other connectors grant nothing on Zabbix
		Grants aws = Grants.ofTenant("aws", List.of(new TenantScope("AWS", 1, "AWS_ACCOUNT", "123456789012", "prod", false)));
		assertTrue(aws.hostGroups().isEmpty());
		assertTrue(hosts(aws).isEmpty());
	}

	@Test
	void aTenantNeverAdministersAServer() {
		assertFalse(acme.allServers());
		assertFalse(AccessResolver.isServerAdmin(acme, SERVER));
		assertFalse(AccessResolver.resolve(acme, SERVER, db).isAll());
	}

	@Test
	void usersAndTenantsResolveTheSameWay() {
		User viewer = new User(5, "v", "v", null, "en", true, false, false, 0, null, null, Set.of(Role.VIEWER), null, null);
		Grants user = Grants.ofUser(viewer, Set.of(SERVER), List.of(new UserScope(SERVER, G_ACME, "acme", true)));
		assertTrue(user.adminServerIds().isEmpty(), "assigned servers count only for SERVER_ADMIN");
		assertEquals(hosts(acme), hosts(user));
		assertEquals(problems(acme), problems(user));

		User admin = new User(1, "a", "a", null, "en", true, false, false, 0, null, null, Set.of(Role.SYSTEM_ADMIN), null, null);
		assertEquals(Set.of("acme-db", "acme-web", "globex-app", "shared-lb"),
				hosts(Grants.ofUser(admin, Set.of(), List.of())));
		User serverAdmin = new User(2, "s", "s", null, "en", true, false, false, 0, null, null, Set.of(Role.SERVER_ADMIN), null, null);
		assertTrue(AccessResolver.isServerAdmin(Grants.ofUser(serverAdmin, Set.of(SERVER), List.of()), SERVER));
		assertFalse(AccessResolver.isServerAdmin(Grants.ofUser(serverAdmin, Set.of(SERVER), List.of()), OTHER_SERVER));
	}
}
