package org.tamacat.monitor.web.api;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonValue;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.tamacat.monitor.common.NotFoundException;
import org.tamacat.monitor.source.SourceConnector;
import org.tamacat.monitor.tenant.Tenant;
import org.tamacat.monitor.tenant.TenantScope;
import org.tamacat.monitor.tenant.TenantService;
import org.tamacat.monitor.tenant.TenantService.TenantInput;
import org.tamacat.monitor.tenant.TenantStatus;
import org.tamacat.monitor.user.Role;
import org.tamacat.monitor.web.WebSession;
import org.tamacat.monitor.zabbix.access.Grants;
import org.tamacat.monitor.zabbix.reader.HostReader;
import org.tamacat.monitor.zabbix.reader.ProblemReader;

/**
 * Tenant management (P11, SYSTEM_ADMIN only).
 * <pre>
 * GET    /api/tenants
 * POST   /api/tenants                  {code, name, description, status, contactName, contactEmail}
 * GET    /api/tenants/sources          connectors and their sources, for assigning ranges
 * GET    /api/tenants/{id}             tenant + scopes
 * PUT    /api/tenants/{id}             same as POST without code
 * DELETE /api/tenants/{id}
 * PUT    /api/tenants/{id}/scopes      {scopes:[{sourceType, sourceId, scopeType, refId, includeSubgroups}]}
 * GET    /api/tenants/{id}/hostgroups  ?server=&amp;q=          what the tenant would see (same parameters as /api/zabbix/...)
 * GET    /api/tenants/{id}/hosts       ?server=&amp;q=&amp;group=&amp;status=
 * GET    /api/tenants/{id}/problems    ?server=&amp;severity=&amp;q=&amp;host=&amp;ack=
 * </pre>
 * The tenant views read Zabbix with the tenant's {@link Grants}: the readers add the host group
 * condition to the SQL, exactly as for a user with the same host group scopes.
 */
@WebServlet(urlPatterns = { "/api/tenants", "/api/tenants/*" })
public class TenantsApi extends ApiServlet {

	private static final long serialVersionUID = 1L;

	private TenantService tenants() {
		return app().tenants();
	}

	@Override
	protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
		requireRole(req, Role.SYSTEM_ADMIN);
		String[] seg = segments(req);
		if (seg.length == 0) {
			ApiSupport.write(res, 200, ApiSupport.array(tenants().findAll(), TenantsApi::tenant));
		} else if (seg.length == 1 && seg[0].equals("sources")) {
			sources(res);
		} else if (seg.length == 1) {
			long id = id(seg[0]);
			Tenant t = tenants().get(id);
			ApiSupport.write(res, 200, Json.createObjectBuilder()
					.add("tenant", tenant(t))
					.add("scopes", scopes(tenants().scopes(id)))
					.build());
		} else if (seg.length == 2) {
			long id = id(seg[0]);
			Tenant t = tenants().get(id);
			Grants g = Grants.ofTenant(t.code(), tenants().scopes(id));
			var zabbix = app().zabbix();
			switch (seg[1]) {
				case "hostgroups" -> ZabbixApi.write(res, zabbix.hostGroups(g, ZabbixApi.serverIds(req),
						ZabbixApi.str(req, "q"), ZabbixApi.page(req, 500)), ZabbixApi::hostGroup);
				case "hosts" -> ZabbixApi.write(res, zabbix.hosts(g, ZabbixApi.serverIds(req),
						new HostReader.HostQuery(ZabbixApi.str(req, "q"), ZabbixApi.longParam(req, "group"),
								ZabbixApi.intParam(req, "status"), ZabbixApi.page(req, 200))), ZabbixApi::host);
				case "problems" -> ZabbixApi.write(res, zabbix.problems(g, ZabbixApi.serverIds(req),
						new ProblemReader.ProblemQuery(ZabbixApi.intParam(req, "severity"), ZabbixApi.str(req, "q"),
								ZabbixApi.longParam(req, "host"), ZabbixApi.boolParam(req, "ack"), ZabbixApi.page(req, 500))),
						ZabbixApi::problem);
				default -> throw new NotFoundException(req.getRequestURI());
			}
		} else {
			throw new NotFoundException(req.getRequestURI());
		}
	}

	@Override
	protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
		requireRole(req, Role.SYSTEM_ADMIN);
		if (segments(req).length != 0) {
			throw new NotFoundException(req.getRequestURI());
		}
		JsonObject b = ApiSupport.readObject(req);
		Tenant t = tenants().create(input(b, ApiSupport.str(b, "code")), WebSession.actor(req));
		ApiSupport.write(res, 201, tenant(t).build());
	}

	@Override
	protected void doPut(HttpServletRequest req, HttpServletResponse res) throws IOException {
		requireRole(req, Role.SYSTEM_ADMIN);
		String[] seg = segments(req);
		if (seg.length == 1) {
			Tenant t = tenants().update(id(seg[0]), input(ApiSupport.readObject(req), null), WebSession.actor(req));
			ApiSupport.write(res, 200, tenant(t).build());
		} else if (seg.length == 2 && seg[1].equals("scopes")) {
			List<TenantScope> saved = tenants().setScopes(id(seg[0]), scopeInput(ApiSupport.readObject(req)),
					WebSession.actor(req));
			ApiSupport.write(res, 200, Json.createObjectBuilder().add("scopes", scopes(saved)).build());
		} else {
			throw new NotFoundException(req.getRequestURI());
		}
	}

	@Override
	protected void doDelete(HttpServletRequest req, HttpServletResponse res) throws IOException {
		requireRole(req, Role.SYSTEM_ADMIN);
		String[] seg = segments(req);
		if (seg.length != 1) {
			throw new NotFoundException(req.getRequestURI());
		}
		tenants().delete(id(seg[0]), WebSession.actor(req));
		ApiSupport.write(res, 200, Json.createObjectBuilder().add("ok", true).build());
	}

	private void sources(HttpServletResponse res) throws IOException {
		JsonArrayBuilder arr = Json.createArrayBuilder();
		for (SourceConnector c : tenants().connectors().all()) {
			JsonArrayBuilder types = Json.createArrayBuilder();
			c.scopeTypes().stream().sorted().forEach(types::add);
			JsonArrayBuilder list = Json.createArrayBuilder();
			for (SourceConnector.Source s : c.sources()) {
				list.add(Json.createObjectBuilder().add("sourceId", s.sourceId()).add("name", s.name()));
			}
			arr.add(Json.createObjectBuilder().add("sourceType", c.sourceType()).add("scopeTypes", types)
					.add("sources", list));
		}
		ApiSupport.write(res, 200, arr.build());
	}

	private JsonArrayBuilder scopes(List<TenantScope> list) {
		JsonArrayBuilder arr = Json.createArrayBuilder();
		for (TenantScope s : list) {
			JsonObjectBuilder b = Json.createObjectBuilder()
					.add("sourceType", s.sourceType())
					.add("sourceId", s.sourceId())
					.add("scopeType", s.scopeType())
					.add("refId", s.refId())
					.add("refName", s.refName())
					.add("includeSubgroups", s.includeSubgroups());
			var source = tenants().connectors().bySourceType(s.sourceType()).flatMap(c -> c.sourceName(s.sourceId()));
			if (source.isPresent()) {
				b.add("sourceName", source.get());
			} else {
				b.addNull("sourceName");
			}
			arr.add(b);
		}
		return arr;
	}

	static JsonObjectBuilder tenant(Tenant t) {
		JsonObjectBuilder b = Json.createObjectBuilder()
				.add("tenantId", t.tenantId())
				.add("code", t.code())
				.add("name", t.name())
				.add("status", t.status().name())
				.add("scopeCount", t.scopeCount())
				.add("createdAt", t.createdAt().toString())
				.add("updatedAt", t.updatedAt().toString());
		nullable(b, "description", t.description());
		nullable(b, "contactName", t.contactName());
		nullable(b, "contactEmail", t.contactEmail());
		return b;
	}

	private static void nullable(JsonObjectBuilder b, String key, String value) {
		if (value == null) {
			b.addNull(key);
		} else {
			b.add(key, value);
		}
	}

	private static TenantInput input(JsonObject b, String code) {
		String status = ApiSupport.str(b, "status");
		return new TenantInput(code, ApiSupport.str(b, "name"), ApiSupport.str(b, "description"),
				status == null ? TenantStatus.ACTIVE
						: TenantStatus.parse(status).orElseThrow(() -> new BadRequestException("unknown status")),
				ApiSupport.str(b, "contactName"), ApiSupport.str(b, "contactEmail"));
	}

	private static List<TenantScope> scopeInput(JsonObject b) {
		List<TenantScope> list = new ArrayList<>();
		if (!(b.get("scopes") instanceof JsonArray a)) {
			throw new BadRequestException("scopes required");
		}
		if (a.size() > TenantService.MAX_SCOPES) {
			throw new BadRequestException("too many scopes");
		}
		for (JsonValue v : a) {
			if (!(v instanceof JsonObject s)) {
				throw new BadRequestException("scope must be an object");
			}
			String sourceType = ApiSupport.str(s, "sourceType");
			String scopeType = ApiSupport.str(s, "scopeType");
			String refId = ApiSupport.str(s, "refId");
			if (sourceType == null || scopeType == null || refId == null || refId.isBlank() || refId.length() > 255) {
				throw new BadRequestException("sourceType, scopeType and refId required");
			}
			list.add(new TenantScope(sourceType, ApiSupport.longValue(s, "sourceId"), scopeType, refId.strip(), null,
					ApiSupport.bool(s, "includeSubgroups", false)));
		}
		return list;
	}
}
