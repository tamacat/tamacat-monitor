package org.tamacat.monitor.zabbix.access;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.tamacat.monitor.tenant.TenantScope;
import org.tamacat.monitor.user.Role;
import org.tamacat.monitor.user.User;
import org.tamacat.monitor.user.UserScope;

/**
 * What someone may read on the Zabbix servers, independent of who it is (P11). An admin console
 * user and a tenant both become one, so the readers and {@link AccessResolver} do not know about
 * users or tenants.
 *
 * @param allServers     everything on every server (SYSTEM_ADMIN)
 * @param adminServerIds everything on these servers (assigned SERVER_ADMIN)
 * @param hostGroups     only the hosts of these host groups on the other servers
 * @param label          who it is, for logs ("user:admin", "tenant:acme")
 */
public record Grants(boolean allServers, Set<Long> adminServerIds, List<HostGroupGrant> hostGroups, String label) {

	public Grants {
		adminServerIds = Set.copyOf(adminServerIds);
		hostGroups = List.copyOf(hostGroups);
		Objects.requireNonNull(label);
	}

	/** An admin console user: roles, assigned servers (SERVER_ADMIN only) and host group scopes. */
	public static Grants ofUser(User user, Set<Long> serverIds, List<UserScope> scopes) {
		return new Grants(user.isSystemAdmin(), user.has(Role.SERVER_ADMIN) ? serverIds : Set.of(),
				scopes.stream().map(HostGroupGrant::of).toList(), "user:" + user.loginId());
	}

	/**
	 * A tenant: only its {@code ZABBIX_HOSTGROUP} ranges. A tenant never administers a server, and
	 * ranges of other connectors are ignored here.
	 */
	public static Grants ofTenant(String tenantCode, List<TenantScope> scopes) {
		List<HostGroupGrant> groups = new ArrayList<>();
		for (TenantScope s : scopes) {
			HostGroupGrant g = HostGroupGrant.of(s);
			if (g != null) {
				groups.add(g);
			}
		}
		return new Grants(false, Set.of(), groups, "tenant:" + tenantCode);
	}
}
