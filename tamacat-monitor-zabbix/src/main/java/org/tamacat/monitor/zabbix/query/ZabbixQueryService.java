package org.tamacat.monitor.zabbix.query;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tamacat.dao.Page;
import org.tamacat.sql.Database;
import org.tamacat.monitor.common.ForbiddenException;
import org.tamacat.monitor.common.NotFoundException;
import org.tamacat.monitor.server.ZabbixServer;
import org.tamacat.monitor.user.User;
import org.tamacat.monitor.user.UserService;
import org.tamacat.monitor.zabbix.HostGroupReader;
import org.tamacat.monitor.zabbix.HostGroupReader.HostGroupSummary;
import org.tamacat.monitor.zabbix.ZabbixSchema;
import org.tamacat.monitor.zabbix.ZabbixServerService;
import org.tamacat.monitor.zabbix.ZabbixVersion;
import org.tamacat.monitor.zabbix.access.AccessResolver;
import org.tamacat.monitor.zabbix.access.Grants;
import org.tamacat.monitor.zabbix.access.AccessScope;
import org.tamacat.monitor.zabbix.reader.ActionReader;
import org.tamacat.monitor.zabbix.reader.AlertReader;
import org.tamacat.monitor.zabbix.reader.HistoryReader;
import org.tamacat.monitor.zabbix.reader.HostReader;
import org.tamacat.monitor.zabbix.reader.ItemReader;
import org.tamacat.monitor.zabbix.reader.LatestDataReader;
import org.tamacat.monitor.zabbix.reader.ProblemReader;
import org.tamacat.monitor.zabbix.reader.ProxyReader;

/**
 * Read access to the Zabbix servers on behalf of a user (P2).
 * <ul>
 * <li>Only servers the user may access, that are enabled and connected with a supported version.</li>
 * <li>The user's {@link AccessScope} is resolved per server and passed to every reader.</li>
 * <li>Searches over several servers run in parallel on virtual threads with a per-server timeout;
 * a failing server is reported in its own result and does not hide the others.</li>
 * </ul>
 */
public final class ZabbixQueryService {

	private static final Logger LOG = LoggerFactory.getLogger(ZabbixQueryService.class);

	/** One server's part of a multi-server result. {@code errorKey} is set when it failed. */
	public record ServerResult<T>(long serverId, String serverName, String zabbixVersion, List<T> items, String errorKey) {
	}

	/** Everything a reader needs for one server. */
	public record Context(ZabbixServer server, Database db, ZabbixSchema schema, AccessScope scope) {
	}

	private final ZabbixServerService servers;
	private final UserService users;
	private final Duration timeout;

	public ZabbixQueryService(ZabbixServerService servers, UserService users, Duration perServerTimeout) {
		this.servers = servers;
		this.users = users;
		this.timeout = perServerTimeout;
	}

	/** The user's grants, loaded once per call. */
	public Grants grants(User user) {
		return Grants.ofUser(user, users.serverIds(user.userId()), users.scopes(user.userId()));
	}

	/** Servers the user can read now (enabled, connected, supported version). */
	public List<ZabbixServer> accessibleServers(User user) {
		return accessibleServers(grants(user));
	}

	/** Servers the grants reach now (enabled, connected, supported version). */
	public List<ZabbixServer> accessibleServers(Grants a) {
		return servers.findAll().stream()
				.filter(s -> s.enabled() && ZabbixServerService.STATUS_OK.equals(s.lastStatus())
						&& ZabbixVersion.fromLabel(s.zabbixVersion()).isPresent())
				.filter(s -> AccessResolver.canAccess(a, s.serverId()))
				.toList();
	}

	public boolean isServerAdmin(User user, long serverId) {
		return AccessResolver.isServerAdmin(grants(user), serverId);
	}

	// ---- reads ----

	public List<ServerResult<HostGroupSummary>> hostGroups(User user, Collection<Long> serverIds, String text, Page page) {
		return hostGroups(grants(user), serverIds, text, page);
	}

	public List<ServerResult<HostGroupSummary>> hostGroups(Grants grants, Collection<Long> serverIds, String text, Page page) {
		return fanOut(grants, serverIds, c -> new HostGroupReader(c.schema()).search(c.db(), c.scope(), text, page));
	}

	public HostGroupSummary hostGroup(User user, long serverId, long groupId) {
		return onServer(user, serverId, c -> new HostGroupReader(c.schema()).get(c.db(), c.scope(), groupId))
				.orElseThrow(() -> new NotFoundException("host group " + groupId));
	}

	public List<ServerResult<HostReader.HostSummary>> hosts(User user, Collection<Long> serverIds, HostReader.HostQuery q) {
		return hosts(grants(user), serverIds, q);
	}

	public List<ServerResult<HostReader.HostSummary>> hosts(Grants grants, Collection<Long> serverIds, HostReader.HostQuery q) {
		return fanOut(grants, serverIds, c -> new HostReader(c.schema()).search(c.db(), c.scope(), q));
	}

	public HostReader.HostDetail host(User user, long serverId, long hostId) {
		return onServer(user, serverId, c -> new HostReader(c.schema()).get(c.db(), c.scope(), hostId))
				.orElseThrow(() -> new NotFoundException("host " + hostId));
	}

	public List<ItemReader.ItemSummary> items(User user, long serverId, ItemReader.ItemQuery q) {
		return onServer(user, serverId, c -> new ItemReader(c.schema()).search(c.db(), c.scope(), q));
	}

	public List<LatestDataReader.LatestRow> latest(User user, long serverId, LatestDataReader.LatestQuery q) {
		return onServer(user, serverId, c -> new LatestDataReader(c.schema()).search(c.db(), c.scope(), q));
	}

	/** Items and their values in a period (history log). */
	public record HistoryResult(List<HistoryReader.ItemRef> items, List<HistoryReader.HistoryRow> rows) {
	}

	public HistoryResult history(User user, long serverId, HistoryReader.HistoryQuery q) {
		HistoryReader.validate(q.from(), q.to(), HistoryReader.MAX_HISTORY_PERIOD);
		return onServer(user, serverId, c -> {
			HistoryReader r = new HistoryReader(c.schema());
			var items = r.items(c.db(), c.scope(), q.itemIds());
			return new HistoryResult(items, r.history(c.db(), items, q));
		});
	}

	public List<HistoryReader.Series> graph(User user, long serverId, HistoryReader.GraphQuery q) {
		return onServer(user, serverId, c -> {
			HistoryReader r = new HistoryReader(c.schema());
			return r.graph(c.db(), r.items(c.db(), c.scope(), q.itemIds()), q, Instant.now());
		});
	}

	public List<ServerResult<ProblemReader.ProblemRow>> problems(User user, Collection<Long> serverIds,
			ProblemReader.ProblemQuery q) {
		return problems(grants(user), serverIds, q);
	}

	public List<ServerResult<ProblemReader.ProblemRow>> problems(Grants grants, Collection<Long> serverIds,
			ProblemReader.ProblemQuery q) {
		return fanOut(grants, serverIds, c -> new ProblemReader().search(c.db(), c.scope(), q));
	}

	public List<ServerResult<AlertReader.AlertRow>> alerts(User user, Collection<Long> serverIds, AlertReader.AlertQuery q) {
		AlertReader.validate(q); // before fan-out, so a bad period is a 400 and not a per-server error
		AlertReader reader = new AlertReader();
		return fanOut(user, serverIds, c -> reader.search(c.db(), c.scope(), q));
	}

	/** Proxies are global in Zabbix: only servers the user administers are searched (others are left out). */
	public List<ServerResult<ProxyReader.ProxySummary>> proxies(User user, Collection<Long> serverIds, String text, Integer mode,
			Page page) {
		Instant now = Instant.now();
		return fanOut(user, adminServers(user, serverIds), c -> new ProxyReader(c.schema()).search(c.db(), text, mode, page, now));
	}

	public List<ServerResult<ProxyReader.ProxyGroupSummary>> proxyGroups(User user, Collection<Long> serverIds) {
		return fanOut(user, adminServers(user, serverIds), c -> new ProxyReader(c.schema()).groups(c.db()));
	}

	/** A proxy and the hosts it monitors. */
	public record ProxyDetail(ProxyReader.ProxySummary proxy, List<ProxyReader.ProxyHost> hosts) {
	}

	public ProxyDetail proxy(User user, long serverId, long proxyId) {
		requireServerAdmin(user, serverId);
		return onServer(user, serverId, c -> {
			ProxyReader r = new ProxyReader(c.schema());
			return r.get(c.db(), proxyId, Instant.now()).map(p -> new ProxyDetail(p, r.hosts(c.db(), proxyId)));
		}).orElseThrow(() -> new NotFoundException("proxy " + proxyId));
	}

	/**
	 * The requested servers (all when empty) the user administers; a set with an impossible id when there is none,
	 * so that fanOut does not read every server.
	 */
	private List<Long> adminServers(User user, Collection<Long> serverIds) {
		Grants a = grants(user);
		List<Long> ids = accessibleServers(a).stream().map(ZabbixServer::serverId)
				.filter(id -> serverIds == null || serverIds.isEmpty() || serverIds.contains(id))
				.filter(id -> AccessResolver.isServerAdmin(a, id)).toList();
		return ids.isEmpty() ? List.of(-1L) : ids;
	}

	/** Actions are global in Zabbix: server administrators only (D-09). */
	public List<ActionReader.ActionSummary> actions(User user, long serverId, Integer eventSource, String text, Page page) {
		requireServerAdmin(user, serverId);
		return onServer(user, serverId, c -> new ActionReader().search(c.db(), eventSource, text, page));
	}

	public ActionReader.ActionDetail action(User user, long serverId, long actionId) {
		requireServerAdmin(user, serverId);
		return onServer(user, serverId, c -> new ActionReader().get(c.db(), actionId))
				.orElseThrow(() -> new NotFoundException("action " + actionId));
	}

	private void requireServerAdmin(User user, long serverId) {
		if (!isServerAdmin(user, serverId)) {
			throw new ForbiddenException();
		}
	}

	// ---- execution ----

	/** Runs {@code fn} on one accessible server. */
	public <T> T onServer(User user, long serverId, Function<Context, T> fn) {
		return onServer(grants(user), serverId, fn);
	}

	/** Runs {@code fn} on one server the grants reach. */
	public <T> T onServer(Grants a, long serverId, Function<Context, T> fn) {
		ZabbixServer s = accessibleServers(a).stream().filter(x -> x.serverId() == serverId).findFirst()
				.orElseThrow(() -> new NotFoundException("server " + serverId));
		return fn.apply(context(a, s));
	}

	/**
	 * Runs {@code fn} on each accessible server in {@code serverIds} (all accessible servers when empty).
	 */
	public <T> List<ServerResult<T>> fanOut(User user, Collection<Long> serverIds, Function<Context, List<T>> fn) {
		return fanOut(grants(user), serverIds, fn);
	}

	/**
	 * Runs {@code fn} on each server in {@code serverIds} the grants reach (all of them when empty).
	 * Each server's reader gets the scope resolved from the grants, so the filter is applied in SQL.
	 */
	public <T> List<ServerResult<T>> fanOut(Grants a, Collection<Long> serverIds, Function<Context, List<T>> fn) {
		List<ZabbixServer> targets = accessibleServers(a).stream()
				.filter(s -> serverIds == null || serverIds.isEmpty() || serverIds.contains(s.serverId()))
				.toList();
		List<ServerResult<T>> results = new ArrayList<>(targets.size());
		// not try-with-resources: close() would wait for a timed-out query; its JDBC query timeout ends it
		ExecutorService ex = Executors.newVirtualThreadPerTaskExecutor();
		try {
			List<Future<List<T>>> futures = new ArrayList<>(targets.size());
			for (ZabbixServer s : targets) {
				futures.add(ex.submit(() -> fn.apply(context(a, s))));
			}
			long deadline = System.nanoTime() + timeout.toNanos();
			for (int i = 0; i < targets.size(); i++) {
				ZabbixServer s = targets.get(i);
				Future<List<T>> f = futures.get(i);
				List<T> items = null;
				String error = null;
				try {
					items = f.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
				} catch (TimeoutException e) {
					f.cancel(true);
					error = "error.server.timeout";
					LOG.warn("Zabbix server {} ({}) timed out", s.serverId(), s.name());
				} catch (ExecutionException e) {
					error = "error.server.query";
					LOG.warn("Zabbix server {} ({}) query failed: {}", s.serverId(), s.name(), e.getCause().toString());
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					error = "error.server.timeout";
				}
				results.add(new ServerResult<>(s.serverId(), s.name(), s.zabbixVersion(),
						items == null ? List.of() : items, error));
			}
		} finally {
			ex.shutdownNow();
		}
		return results;
	}

	private Context context(Grants a, ZabbixServer s) {
		Database db = servers.database(s);
		return new Context(s, db, servers.schema(s), AccessResolver.resolve(a, s.serverId(), db));
	}

	public Optional<ZabbixServer> server(long serverId) {
		return servers.find(serverId);
	}
}
