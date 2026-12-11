package org.tamacat.monitor.zabbix.access;

import org.tamacat.monitor.tenant.TenantScope;
import org.tamacat.monitor.user.UserScope;

/**
 * Permission to read the hosts of one host group on one Zabbix server: the {@code ZABBIX_HOSTGROUP}
 * range of ROADMAP.md 4.2. A user scope and a tenant range of that type both become one.
 *
 * @param includeSubgroups also groups named "{current name}/..."
 */
public record HostGroupGrant(long serverId, long hostgroupId, boolean includeSubgroups) {

	public static HostGroupGrant of(UserScope s) {
		return new HostGroupGrant(s.serverId(), s.hostgroupId(), s.includeSubgroups());
	}

	/** Null when the range is not a Zabbix host group (or its id is malformed). */
	public static HostGroupGrant of(TenantScope s) {
		if (!TenantScope.ZABBIX.equals(s.sourceType()) || !TenantScope.ZABBIX_HOSTGROUP.equals(s.scopeType())) {
			return null;
		}
		try {
			return new HostGroupGrant(s.sourceId(), Long.parseLong(s.refId()), s.includeSubgroups());
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
