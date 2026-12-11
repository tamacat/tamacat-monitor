package org.tamacat.monitor.source;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The connectors of this installation, by source type. */
public final class SourceConnectors {

	private final Map<String, SourceConnector> bySourceType = new LinkedHashMap<>();
	private final Map<String, SourceConnector> byScopeType = new LinkedHashMap<>();

	public SourceConnectors(List<SourceConnector> connectors) {
		for (SourceConnector c : connectors) {
			if (bySourceType.putIfAbsent(c.sourceType(), c) != null) {
				throw new IllegalArgumentException("duplicate source type " + c.sourceType());
			}
			for (String t : c.scopeTypes()) {
				if (byScopeType.putIfAbsent(t, c) != null) {
					throw new IllegalArgumentException("duplicate scope type " + t);
				}
			}
		}
	}

	public List<SourceConnector> all() {
		return List.copyOf(bySourceType.values());
	}

	public Optional<SourceConnector> bySourceType(String sourceType) {
		return Optional.ofNullable(bySourceType.get(sourceType));
	}

	/** The connector that checks a scope type. */
	public Optional<SourceConnector> byScopeType(String scopeType) {
		return Optional.ofNullable(byScopeType.get(scopeType));
	}
}
