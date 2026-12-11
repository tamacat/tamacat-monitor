package org.tamacat.monitor.zabbix.access;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.tamacat.dao.Conditions;
import org.tamacat.dao.SqlBuilder;
import org.tamacat.sql.LikeMode;
import org.tamacat.sql.SqlOperations;

/**
 * Computes the {@link AccessScope} of {@link Grants} on a Zabbix server.
 * <ul>
 * <li>All servers (SYSTEM_ADMIN): everything on every server.</li>
 * <li>Administered servers (SERVER_ADMIN): everything on those servers.</li>
 * <li>Otherwise: the granted host groups of that server; a grant with "include subgroups" also
 * permits groups named {@code <name>/...} (resolved by the current group name in Zabbix).</li>
 * </ul>
 */
public final class AccessResolver {

	private AccessResolver() {
	}

	/** Full control of the server (all settings, actions). */
	public static boolean isServerAdmin(Grants g, long serverId) {
		return g.allServers() || g.adminServerIds().contains(serverId);
	}

	/** Something on the server can be seen. */
	public static boolean canAccess(Grants g, long serverId) {
		return isServerAdmin(g, serverId) || g.hostGroups().stream().anyMatch(s -> s.serverId() == serverId);
	}

	/**
	 * @param zabbix the Zabbix DB of the server (used only for subgroups)
	 */
	public static AccessScope resolve(Grants g, long serverId, SqlOperations zabbix) {
		if (isServerAdmin(g, serverId)) {
			return AccessScope.ALL;
		}
		Set<Long> ids = new HashSet<>();
		for (HostGroupGrant s : g.hostGroups()) {
			if (s.serverId() != serverId) {
				continue;
			}
			ids.add(s.hostgroupId());
			if (s.includeSubgroups()) {
				ids.addAll(subgroups(zabbix, s.hostgroupId()));
			}
		}
		return AccessScope.of(ids);
	}

	/** Groups whose name starts with "{current name of the group}/". */
	static List<Long> subgroups(SqlOperations zabbix, long groupId) {
		String name = zabbix.queryOne(SqlBuilder.of("select name from hstgrp").where(Conditions.eq("groupid", groupId)).build(),
				r -> r.getString("name")).orElse(null);
		if (name == null) {
			return List.of();
		}
		return zabbix.queryList(SqlBuilder.of("select groupid from hstgrp")
				.where(Conditions.like("name", name + "/", LikeMode.PREFIX)).build(), r -> r.getLong("groupid"));
	}
}
