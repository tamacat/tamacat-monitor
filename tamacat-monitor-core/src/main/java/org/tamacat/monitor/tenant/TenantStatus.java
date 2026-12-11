package org.tamacat.monitor.tenant;

import java.util.Optional;

/** State of a tenant. A suspended tenant keeps its data; the portal (P16) refuses its users. */
public enum TenantStatus {
	ACTIVE, SUSPENDED;

	public static Optional<TenantStatus> parse(String s) {
		for (TenantStatus v : values()) {
			if (v.name().equals(s)) {
				return Optional.of(v);
			}
		}
		return Optional.empty();
	}
}
