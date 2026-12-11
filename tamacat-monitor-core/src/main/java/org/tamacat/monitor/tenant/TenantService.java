package org.tamacat.monitor.tenant;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.tamacat.sql.Database;
import org.tamacat.monitor.audit.AuditLog;
import org.tamacat.monitor.audit.AuditLog.Result;
import org.tamacat.monitor.common.ConflictException;
import org.tamacat.monitor.common.NotFoundException;
import org.tamacat.monitor.common.ValidationException;
import org.tamacat.monitor.source.SourceConnector;
import org.tamacat.monitor.source.SourceConnectors;
import org.tamacat.monitor.user.Actor;

/**
 * Tenants and their ranges (P11, ROADMAP.md 4.2). Managed by SYSTEM_ADMIN in the admin console.
 * <p>
 * Ranges are checked through the {@link SourceConnector} of their scope type: the source and the
 * range must exist when they are assigned, and the current name is stored with them.
 */
public final class TenantService {

	public static final int MAX_SCOPES = 1000;
	private static final Pattern CODE = Pattern.compile("[a-z0-9][a-z0-9-]{1,49}");
	private static final Pattern EMAIL = Pattern.compile("[^@\\s]{1,64}@[^@\\s]{1,189}");

	/** Input for create / update. The code cannot be changed after creation. */
	public record TenantInput(String code, String name, String description, TenantStatus status, String contactName,
			String contactEmail) {
	}

	private final Database db;
	private final TenantRepository repo = new TenantRepository();
	private final AuditLog audit;
	private final Clock clock;
	private final SourceConnectors connectors;

	public TenantService(Database db, AuditLog audit, Clock clock, SourceConnectors connectors) {
		this.db = db;
		this.audit = audit;
		this.clock = clock;
		this.connectors = connectors;
	}

	public SourceConnectors connectors() {
		return connectors;
	}

	public List<Tenant> findAll() {
		return repo.findAll(db);
	}

	public Tenant get(long tenantId) {
		return repo.findById(db, tenantId).orElseThrow(() -> new NotFoundException("tenant " + tenantId));
	}

	public List<TenantScope> scopes(long tenantId) {
		get(tenantId);
		return repo.findScopes(db, tenantId);
	}

	public Tenant create(TenantInput in, Actor actor) {
		validate(in, true);
		Instant now = clock.instant();
		String code = in.code().strip();
		String name = in.name().strip();
		long id = db.inTransaction(tx -> {
			if (repo.existsOther(tx, "code", code, 0)) {
				throw new ConflictException("error.tenant.duplicateCode");
			}
			if (repo.existsOther(tx, "name", name, 0)) {
				throw new ConflictException("error.tenant.duplicateName");
			}
			long newId = repo.insert(tx, code, name, strip(in.description()), in.status(), strip(in.contactName()),
					strip(in.contactEmail()), now);
			audit.record(tx, actor, null, "tenant", code, "create", Result.SUCCESS, Map.of("status", in.status().name()));
			return newId;
		});
		return get(id);
	}

	public Tenant update(long tenantId, TenantInput in, Actor actor) {
		validate(in, false);
		Instant now = clock.instant();
		String name = in.name().strip();
		db.inTransaction(tx -> {
			Tenant before = repo.findById(tx, tenantId).orElseThrow(() -> new NotFoundException("tenant " + tenantId));
			if (repo.existsOther(tx, "name", name, tenantId)) {
				throw new ConflictException("error.tenant.duplicateName");
			}
			repo.update(tx, tenantId, name, strip(in.description()), in.status(), strip(in.contactName()),
					strip(in.contactEmail()), now);
			Map<String, Object> detail = new LinkedHashMap<>();
			if (before.status() != in.status()) {
				detail.put("status", before.status() + " -> " + in.status());
			}
			if (!before.name().equals(name)) {
				detail.put("name", name);
			}
			audit.record(tx, actor, null, "tenant", before.code(), "update", Result.SUCCESS, detail);
			return null;
		});
		return get(tenantId);
	}

	public void delete(long tenantId, Actor actor) {
		db.inTransaction(tx -> {
			Tenant t = repo.findById(tx, tenantId).orElseThrow(() -> new NotFoundException("tenant " + tenantId));
			repo.delete(tx, tenantId);
			audit.record(tx, actor, null, "tenant", t.code(), "delete", Result.SUCCESS, Map.of("scopes", t.scopeCount()));
			return null;
		});
	}

	/**
	 * Replaces the ranges of a tenant. Each range is checked in its source (outside the central DB
	 * transaction, since that reads the source); the stored name is the current one.
	 */
	public List<TenantScope> setScopes(long tenantId, List<TenantScope> scopes, Actor actor) {
		get(tenantId);
		if (scopes.size() > MAX_SCOPES) {
			throw ValidationException.of("scopes", "error.tenant.tooManyScopes");
		}
		List<TenantScope> checked = new ArrayList<>(scopes.size());
		Set<String> keys = new HashSet<>();
		for (TenantScope s : scopes) {
			SourceConnector c = connectors.byScopeType(s.scopeType())
					.filter(x -> x.sourceType().equals(s.sourceType()))
					.orElseThrow(() -> ValidationException.of("scopes", "error.tenant.scopeType"));
			if (!keys.add(s.key())) {
				continue;
			}
			String name = c.resolveName(s.sourceId(), s.scopeType(), s.refId());
			checked.add(new TenantScope(s.sourceType(), s.sourceId(), s.scopeType(), s.refId(), name,
					s.includeSubgroups()));
		}
		Instant now = clock.instant();
		db.inTransaction(tx -> {
			Tenant t = repo.findById(tx, tenantId).orElseThrow(() -> new NotFoundException("tenant " + tenantId));
			repo.setScopes(tx, tenantId, checked, now);
			audit.record(tx, actor, null, "tenant", t.code(), "assign", Result.SUCCESS, Map.of("scopes", checked.size()));
			return null;
		});
		return repo.findScopes(db, tenantId);
	}

	private static void validate(TenantInput in, boolean creating) {
		ValidationException.Collector v = new ValidationException.Collector();
		if (creating) {
			v.check(in.code() != null && CODE.matcher(in.code().strip()).matches(), "code", "error.tenant.code");
		}
		v.check(in.name() != null && !in.name().isBlank() && in.name().strip().length() <= 200, "name",
				"error.tenant.name");
		v.check(in.description() == null || in.description().strip().length() <= 1000, "description",
				"error.tenant.description");
		v.check(in.status() != null, "status", "error.tenant.status");
		v.check(in.contactName() == null || in.contactName().strip().length() <= 200, "contactName",
				"error.tenant.contactName");
		v.check(in.contactEmail() == null || in.contactEmail().isBlank()
				|| (in.contactEmail().strip().length() <= 254 && EMAIL.matcher(in.contactEmail().strip()).matches()),
				"contactEmail", "error.email");
		v.throwIfAny();
	}

	private static String strip(String s) {
		return s == null || s.isBlank() ? null : s.strip();
	}
}
