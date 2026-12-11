package org.tamacat.monitor.tenant;

import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.tamacat.dao.BindValue;
import org.tamacat.dao.PreparedSql;
import org.tamacat.sql.Row;
import org.tamacat.sql.SqlOperations;

/** Central DB access for {@code tenants} and {@code tenant_scopes}. */
public final class TenantRepository {

	private static final String COLUMNS = "tenant_id, code, name, description, status, contact_name, contact_email, "
			+ "created_at, updated_at, "
			+ "(select count(*) from tenant_scopes s where s.tenant_id = tenants.tenant_id) as scope_count";

	private static Tenant map(Row r) throws SQLException {
		return new Tenant(r.getLong("tenant_id"), r.getString("code"), r.getString("name"), r.getString("description"),
				TenantStatus.parse(r.getString("status")).orElse(TenantStatus.SUSPENDED), r.getString("contact_name"),
				r.getString("contact_email"), r.getInt("scope_count"), r.getInstant("created_at"),
				r.getInstant("updated_at"));
	}

	private static TenantScope mapScope(Row r) throws SQLException {
		return new TenantScope(r.getString("source_type"), r.getLong("source_id"), r.getString("scope_type"),
				r.getString("ref_id"), r.getString("ref_name"), r.getBoolean("include_subgroups"));
	}

	public List<Tenant> findAll(SqlOperations db) {
		return db.queryList(PreparedSql.of("select " + COLUMNS + " from tenants order by code"), TenantRepository::map);
	}

	public Optional<Tenant> findById(SqlOperations db, long tenantId) {
		return db.queryOne(PreparedSql.of("select " + COLUMNS + " from tenants where tenant_id = ?", tenantId),
				TenantRepository::map);
	}

	/** Another tenant with the code or the name, if any. */
	public boolean existsOther(SqlOperations db, String column, String value, long exceptTenantId) {
		String col = switch (column) {
			case "code", "name" -> column;
			default -> throw new IllegalArgumentException(column);
		};
		return db.queryOne(PreparedSql.of("select tenant_id from tenants where " + col + " = ? and tenant_id <> ?",
				value, exceptTenantId), r -> r.getLong("tenant_id")).isPresent();
	}

	public long insert(SqlOperations db, String code, String name, String description, TenantStatus status,
			String contactName, String contactEmail, Instant now) {
		return db.insertAndGetKey(PreparedSql.of("insert into tenants (code, name, description, status, contact_name, "
				+ "contact_email, created_at, updated_at) values (?, ?, ?, ?, ?, ?, ?, ?)", code, name,
				nullable(description), status.name(), nullable(contactName), nullable(contactEmail), now, now));
	}

	public void update(SqlOperations db, long tenantId, String name, String description, TenantStatus status,
			String contactName, String contactEmail, Instant now) {
		db.update(PreparedSql.of("update tenants set name = ?, description = ?, status = ?, contact_name = ?, "
				+ "contact_email = ?, updated_at = ? where tenant_id = ?", name, nullable(description), status.name(),
				nullable(contactName), nullable(contactEmail), now, tenantId));
	}

	public void delete(SqlOperations db, long tenantId) {
		db.update(PreparedSql.of("delete from tenant_scopes where tenant_id = ?", tenantId));
		db.update(PreparedSql.of("delete from tenants where tenant_id = ?", tenantId));
	}

	public List<TenantScope> findScopes(SqlOperations db, long tenantId) {
		return db.queryList(PreparedSql.of("select source_type, source_id, scope_type, ref_id, ref_name, include_subgroups "
				+ "from tenant_scopes where tenant_id = ? order by scope_type, source_id, ref_name, ref_id", tenantId),
				TenantRepository::mapScope);
	}

	public void setScopes(SqlOperations db, long tenantId, List<TenantScope> scopes, Instant now) {
		db.update(PreparedSql.of("delete from tenant_scopes where tenant_id = ?", tenantId));
		for (TenantScope s : scopes) {
			db.update(PreparedSql.of("insert into tenant_scopes (tenant_id, source_type, source_id, scope_type, ref_id, "
					+ "ref_name, include_subgroups, created_at) values (?, ?, ?, ?, ?, ?, ?, ?)", tenantId,
					s.sourceType(), s.sourceId(), s.scopeType(), s.refId(), truncate(s.refName(), 255),
					s.includeSubgroups(), now));
		}
	}

	/** Removes the ranges on a deleted source (the connector calls this in its delete transaction). */
	public int deleteScopesOfSource(SqlOperations db, String sourceType, long sourceId) {
		return db.update(PreparedSql.of("delete from tenant_scopes where source_type = ? and source_id = ?",
				sourceType, sourceId));
	}

	private static Object nullable(String s) {
		return s == null || s.isBlank() ? BindValue.ofNull(Types.VARCHAR) : s;
	}

	private static String truncate(String s, int max) {
		return s == null || s.length() <= max ? s : s.substring(0, max);
	}
}
