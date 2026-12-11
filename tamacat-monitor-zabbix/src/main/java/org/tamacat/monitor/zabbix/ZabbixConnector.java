package org.tamacat.monitor.zabbix;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tamacat.monitor.common.NotFoundException;
import org.tamacat.monitor.common.ValidationException;
import org.tamacat.monitor.server.ZabbixServer;
import org.tamacat.monitor.source.SourceConnector;
import org.tamacat.monitor.tenant.TenantScope;
import org.tamacat.monitor.zabbix.access.AccessScope;

/**
 * Zabbix as a {@link SourceConnector}: the sources are the registered Zabbix servers and the
 * ranges are host groups ({@code ZABBIX_HOSTGROUP}).
 */
public final class ZabbixConnector implements SourceConnector {

	private static final Logger LOG = LoggerFactory.getLogger(ZabbixConnector.class);

	private final ZabbixServerService servers;

	public ZabbixConnector(ZabbixServerService servers) {
		this.servers = servers;
	}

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
		return servers.findAll().stream().map(s -> new Source(s.serverId(), s.name())).toList();
	}

	@Override
	public Optional<String> sourceName(long sourceId) {
		return servers.find(sourceId).map(ZabbixServer::name);
	}

	@Override
	public String resolveName(long sourceId, String scopeType, String refId) {
		if (!TenantScope.ZABBIX_HOSTGROUP.equals(scopeType)) {
			throw ValidationException.of("scopes", "error.tenant.scopeType");
		}
		long groupId;
		try {
			groupId = Long.parseLong(refId);
		} catch (NumberFormatException e) {
			throw ValidationException.of("scopes", "error.tenant.scopeRef");
		}
		ZabbixServer s;
		try {
			s = servers.get(sourceId);
		} catch (NotFoundException e) {
			throw ValidationException.of("scopes", "error.tenant.scopeSource");
		}
		try {
			return new HostGroupReader(servers.schema(s)).get(servers.database(s), AccessScope.ALL, groupId)
					.map(HostGroupReader.HostGroupSummary::name)
					.orElseThrow(() -> ValidationException.of("scopes", "error.tenant.scopeRef"));
		} catch (ValidationException e) {
			throw e;
		} catch (RuntimeException e) {
			// connection error or unsupported version: the range cannot be checked now
			LOG.warn("Cannot check host group {} on Zabbix server {}: {}", groupId, sourceId, e.toString());
			throw ValidationException.of("scopes", "error.tenant.scopeSourceUnavailable");
		}
	}
}
