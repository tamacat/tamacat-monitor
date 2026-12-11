package org.tamacat.monitor.tenant;

import java.util.Objects;

/**
 * A range assigned to a tenant ({@code tenant_scopes}). See ROADMAP.md 4.2.
 *
 * @param sourceType        connector, e.g. {@code ZABBIX}
 * @param sourceId          source of that connector (ZABBIX: the Zabbix server id)
 * @param scopeType         kind of range, e.g. {@code ZABBIX_HOSTGROUP}
 * @param refId             id of the range in the source (ZABBIX_HOSTGROUP: the host group id)
 * @param refName           name at the time of assignment
 * @param includeSubgroups  ZABBIX_HOSTGROUP: also groups named "{name}/..." (same rule as user scopes)
 */
public record TenantScope(String sourceType, long sourceId, String scopeType, String refId, String refName,
		boolean includeSubgroups) {

	public static final String ZABBIX = "ZABBIX";
	public static final String ZABBIX_HOSTGROUP = "ZABBIX_HOSTGROUP";

	public TenantScope {
		Objects.requireNonNull(sourceType);
		Objects.requireNonNull(scopeType);
		Objects.requireNonNull(refId);
		refName = refName == null ? "" : refName;
	}

	public static TenantScope zabbixHostGroup(long serverId, long groupId, String groupName, boolean includeSubgroups) {
		return new TenantScope(ZABBIX, serverId, ZABBIX_HOSTGROUP, Long.toString(groupId), groupName, includeSubgroups);
	}

	/** Identity of the range (a tenant has each range once). */
	public String key() {
		return scopeType + ":" + sourceId + ":" + refId;
	}
}
