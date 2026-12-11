package org.tamacat.monitor.tenant;

import java.time.Instant;

/**
 * A tenant: a customer or a division that is given ranges of the monitored resources.
 *
 * @param code       short identifier (lower case letters, digits, "-")
 * @param scopeCount number of assigned ranges
 */
public record Tenant(
		long tenantId,
		String code,
		String name,
		String description,
		TenantStatus status,
		String contactName,
		String contactEmail,
		int scopeCount,
		Instant createdAt,
		Instant updatedAt) {
}
