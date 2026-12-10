package org.tamacat.monitor.zabbix.reader;

import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.tamacat.dao.Conditions;
import org.tamacat.dao.Page;
import org.tamacat.dao.Param;
import org.tamacat.dao.PreparedSql;
import org.tamacat.dao.SqlBuilder;
import org.tamacat.dao.Sort;
import org.tamacat.sql.LikeMode;
import org.tamacat.sql.Row;
import org.tamacat.sql.SqlOperations;
import org.tamacat.monitor.zabbix.ZabbixSchema;
import org.tamacat.monitor.zabbix.ZabbixVersion;

/**
 * Reads Zabbix proxies and proxy groups with their state and load (hosts, enabled items).
 * <p>
 * Proxies are global objects of a server: callers allow this to server administrators only (as actions).
 * <ul>
 * <li>6.0: proxies are rows of {@code hosts} (status 5 active, 6 passive) with {@code lastaccess}; hosts reference
 * them by {@code hosts.proxy_hostid}; the address of a passive proxy is its interface. Version and state are not
 * stored, so the state is estimated from the last access ({@link #ONLINE_WITHIN}).</li>
 * <li>7.0 / 8.0: {@code proxy} and {@code proxy_rtdata} (last access, version, compatibility, state). Hosts are
 * monitored by a proxy ({@code hosts.monitored_by = 1}, {@code hosts.proxyid}) or by a proxy group
 * ({@code monitored_by = 2}); the proxy a group assigned is in {@code host_proxy}.</li>
 * </ul>
 */
public final class ProxyReader {

	/** 6.0: a proxy seen within this period is shown as online. */
	public static final Duration ONLINE_WITHIN = Duration.ofMinutes(5);
	public static final int MAX_HOSTS = 1000;

	/**
	 * @param mode           0 active, 1 passive
	 * @param address        passive: address:port; active: allowed addresses (may be empty)
	 * @param version        e.g. 70032 for 7.0.32; null when unknown (6.0, never connected)
	 * @param compatibility  0 undefined, 1 current, 2 outdated, 3 unsupported; null on 6.0
	 * @param state          0 unknown, 1 offline, 2 online (6.0: estimated from the last access)
	 */
	public record ProxySummary(long proxyId, String name, int mode, String address, String description, Instant lastAccess,
			Integer version, Integer compatibility, int state, Long proxyGroupId, String proxyGroup, long hostCount,
			long itemCount) {
	}

	/**
	 * @param state 0 unknown, 1 offline, 2 recovering, 3 online, 4 degraded
	 */
	public record ProxyGroupSummary(long proxyGroupId, String name, String description, String failoverDelay,
			String minOnline, int state, int proxyCount, int onlineCount) {
	}

	/** A host monitored by the proxy; {@code viaGroup} when a proxy group assigned it. */
	public record ProxyHost(long hostId, String host, String name, int status, boolean viaGroup) {
	}

	private final ZabbixSchema schema;

	public ProxyReader(ZabbixSchema schema) {
		this.schema = schema;
	}

	private boolean v60() {
		return schema.version() == ZabbixVersion.V6_0;
	}

	public List<ProxySummary> search(SqlOperations db, String text, Integer mode, Page page, Instant now) {
		return list(db, null, text, mode, page, now);
	}

	public Optional<ProxySummary> get(SqlOperations db, long proxyId, Instant now) {
		return list(db, proxyId, null, null, Page.first(1), now).stream().findFirst();
	}

	private List<ProxySummary> list(SqlOperations db, Long proxyId, String text, Integer mode, Page page, Instant now) {
		List<Param> where = new ArrayList<>();
		String sql;
		if (v60()) {
			where.add(Param.of("p.status in (5, 6)"));
			if (proxyId != null) {
				where.add(Conditions.eq("p.hostid", proxyId));
			}
			if (mode != null) {
				where.add(Conditions.eq("p.status", mode == 0 ? 5 : 6));
			}
			if (text != null && !text.isBlank()) {
				where.add(Conditions.likeIgnoreCase("p.host", text.strip(), LikeMode.CONTAINS));
			}
			sql = "select p.hostid as proxyid, p.host as name, p.status - 5 as mode, p.description, p.lastaccess, "
					+ "p.proxy_address, pi.useip, pi.ip, pi.dns, pi.port, null as version, null as compatibility, null as state, "
					+ "null as proxy_groupid, null as group_name from hosts p "
					+ "left join interface pi on pi.hostid = p.hostid and pi.main = 1";
		} else {
			if (proxyId != null) {
				where.add(Conditions.eq("p.proxyid", proxyId));
			}
			if (mode != null) {
				where.add(Conditions.eq("p.operating_mode", mode));
			}
			if (text != null && !text.isBlank()) {
				where.add(Conditions.likeIgnoreCase("p.name", text.strip(), LikeMode.CONTAINS));
			}
			sql = "select p.proxyid, p.name, p.operating_mode as mode, p.description, r.lastaccess, "
					+ "p.allowed_addresses as proxy_address, 1 as useip, p.address as ip, '' as dns, p.port, r.version, "
					+ "r.compatibility, r.state, p.proxy_groupid, g.name as group_name from proxy p "
					+ "left join proxy_rtdata r on r.proxyid = p.proxyid "
					+ "left join proxy_group g on g.proxy_groupid = p.proxy_groupid";
		}
		var built = SqlBuilder.of(sql).where(where).orderBy(Sort.asc("name")).build(db.dialect(), page);
		List<ProxySummary> rows = db.queryList(built, r -> row(r, now));
		if (rows.isEmpty()) {
			return rows;
		}
		Map<Long, long[]> load = load(db, rows.stream().map(ProxySummary::proxyId).toList());
		List<ProxySummary> out = new ArrayList<>(rows.size());
		for (ProxySummary p : rows) {
			long[] l = load.getOrDefault(p.proxyId(), new long[2]);
			out.add(new ProxySummary(p.proxyId(), p.name(), p.mode(), p.address(), p.description(), p.lastAccess(), p.version(),
					p.compatibility(), p.state(), p.proxyGroupId(), p.proxyGroup(), l[0], l[1]));
		}
		return out;
	}

	/** {proxyId: [hosts, enabled items of monitored hosts]} */
	private Map<Long, long[]> load(SqlOperations db, List<Long> proxyIds) {
		Map<Long, long[]> map = new HashMap<>();
		String hosts = hostsOf(proxyIds);
		List<Object> args = new ArrayList<>();
		for (int n = v60() ? 1 : 2; n > 0; n--) {
			args.addAll(proxyIds); // the IN list of each part of hostsOf
		}
		Object[] a = args.toArray();
		db.queryList(PreparedSql.of("select x.proxyid, count(*) from (" + hosts + ") x group by x.proxyid", a), r -> {
			map.computeIfAbsent(r.getLong(1), k -> new long[2])[0] = r.getLong(2);
			return null;
		});
		db.queryList(PreparedSql.of("select x.proxyid, count(*) from (" + hosts + ") x join hosts h on h.hostid = x.hostid "
				+ "join items i on i.hostid = x.hostid where h.status = 0 and i.status = 0 and i.flags in (0, 4) group by x.proxyid",
				a), r -> {
			map.computeIfAbsent(r.getLong(1), k -> new long[2])[1] = r.getLong(2);
			return null;
		});
		return map;
	}

	/** "select hostid, proxyid" of hosts (not templates, not prototypes) monitored by the proxies; one IN list per part. */
	private String hostsOf(List<Long> proxyIds) {
		String in = "?" + ",?".repeat(proxyIds.size() - 1);
		if (v60()) {
			return "select hostid, proxy_hostid as proxyid from hosts where status in (0, 1) and flags in (0, 4) "
					+ "and proxy_hostid in (" + in + ")";
		}
		return "select hostid, proxyid from hosts where status in (0, 1) and flags in (0, 4) and monitored_by = 1 "
				+ "and proxyid in (" + in + ") union all select hp.hostid, hp.proxyid from host_proxy hp "
				+ "join hosts hh on hh.hostid = hp.hostid where hh.status in (0, 1) and hh.monitored_by = 2 "
				+ "and hp.proxyid in (" + in + ")";
	}

	/** Hosts monitored by the proxy, by name. */
	public List<ProxyHost> hosts(SqlOperations db, long proxyId) {
		String sql = v60()
				? "select hostid, host, name, status, 0 as via_group from hosts where status in (0, 1) and flags in (0, 4) "
						+ "and proxy_hostid = ?"
				: "select hostid, host, name, status, 0 as via_group from hosts where status in (0, 1) and flags in (0, 4) "
						+ "and monitored_by = 1 and proxyid = ? union all select h.hostid, h.host, h.name, h.status, 1 "
						+ "from host_proxy hp join hosts h on h.hostid = hp.hostid where h.status in (0, 1) "
						+ "and h.monitored_by = 2 and hp.proxyid = ?";
		var q = v60() ? PreparedSql.of(sql + " order by name", proxyId)
				: PreparedSql.of("select * from (" + sql + ") x order by name", proxyId, proxyId);
		return db.queryList(db.dialect().paginate(q, Page.first(MAX_HOSTS)), r -> new ProxyHost(r.getLong("hostid"),
				r.getString("host"), r.getString("name"), r.getInt("status"), r.getInt("via_group") == 1));
	}

	/** Proxy groups (7.0+); empty on 6.0. */
	public List<ProxyGroupSummary> groups(SqlOperations db) {
		if (v60()) {
			return List.of();
		}
		var sql = PreparedSql.of("select g.proxy_groupid, g.name, g.description, g.failover_delay, g.min_online, r.state, "
				+ "count(p.proxyid) as proxies, sum(case when pr.state = 2 then 1 else 0 end) as online "
				+ "from proxy_group g left join proxy_group_rtdata r on r.proxy_groupid = g.proxy_groupid "
				+ "left join proxy p on p.proxy_groupid = g.proxy_groupid left join proxy_rtdata pr on pr.proxyid = p.proxyid "
				+ "group by g.proxy_groupid, g.name, g.description, g.failover_delay, g.min_online, r.state order by g.name");
		return db.queryList(sql, r -> {
			Integer state = r.getNullableInt("state");
			Long online = r.getNullableLong("online");
			return new ProxyGroupSummary(r.getLong("proxy_groupid"), r.getString("name"), r.getString("description"),
					r.getString("failover_delay"), r.getString("min_online"), state == null ? 0 : state, r.getInt("proxies"),
					online == null ? 0 : online.intValue());
		});
	}

	private ProxySummary row(Row r, Instant now) throws SQLException {
		int mode = r.getInt("mode");
		Instant last = r.getEpochSecond("lastaccess");
		if (last != null && last.getEpochSecond() == 0) {
			last = null;
		}
		String address;
		if (mode == 1) {
			String host = r.getInt("useip") == 1 ? r.getString("ip") : r.getString("dns");
			String port = r.getString("port");
			address = host == null || host.isBlank() ? "" : host + (port == null || port.isBlank() ? "" : ":" + port);
		} else {
			address = nz(r.getString("proxy_address"));
		}
		Integer version = r.getNullableInt("version");
		Integer state = r.getNullableInt("state");
		if (v60()) {
			state = last == null ? 0 : Duration.between(last, now).compareTo(ONLINE_WITHIN) <= 0 ? 2 : 1;
		}
		return new ProxySummary(r.getLong("proxyid"), r.getString("name"), mode, address, nz(r.getString("description")), last,
				version == null || version == 0 ? null : version, r.getNullableInt("compatibility"), state == null ? 0 : state,
				r.getNullableLong("proxy_groupid"), r.getString("group_name"), 0, 0);
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}
}
