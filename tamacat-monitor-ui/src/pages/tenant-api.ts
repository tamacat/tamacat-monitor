export const STATUSES = ['ACTIVE', 'SUSPENDED'] as const;

export interface Tenant {
  tenantId: number;
  code: string;
  name: string;
  description: string | null;
  status: (typeof STATUSES)[number];
  contactName: string | null;
  contactEmail: string | null;
  scopeCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface TenantScope {
  sourceType: string;
  sourceId: number;
  /** null when the source was deleted */
  sourceName: string | null;
  scopeType: string;
  refId: string;
  refName: string;
  includeSubgroups: boolean;
}

export interface TenantDetail {
  tenant: Tenant;
  scopes: TenantScope[];
}

/** Connector and type of the ranges that can be assigned: host groups of Zabbix servers. */
export const ZABBIX = 'ZABBIX';
export const ZABBIX_HOSTGROUP = 'ZABBIX_HOSTGROUP';

export interface SourceType {
  sourceType: string;
  sources: { sourceId: number; name: string }[];
}
