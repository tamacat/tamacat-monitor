package org.tamacat.monitor.source;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A kind of monitored source (P11): Zabbix today, AWS / Azure / tamacat-tracker later.
 * <p>
 * The core module (tenants, users) knows sources only through this interface, so that a new
 * connector module can be added without changing the tenant model or its tables. Each connector
 * owns the scope types it can check ({@code ZABBIX_HOSTGROUP}, later {@code AWS_ACCOUNT}, ...).
 */
public interface SourceConnector {

	/** A registered source of this connector (a Zabbix server, an AWS account, ...). */
	record Source(long sourceId, String name) {
	}

	/** Value of {@code tenant_scopes.source_type}, e.g. {@code ZABBIX}. */
	String sourceType();

	/** Scope types this connector checks, e.g. {@code ZABBIX_HOSTGROUP}. */
	Set<String> scopeTypes();

	/** The registered sources, for choosing one when a range is assigned. */
	List<Source> sources();

	Optional<String> sourceName(long sourceId);

	/**
	 * Checks that the range exists in the source now and returns its current name.
	 *
	 * @throws org.tamacat.monitor.common.ValidationException if the source or the range does not exist
	 */
	String resolveName(long sourceId, String scopeType, String refId);
}
