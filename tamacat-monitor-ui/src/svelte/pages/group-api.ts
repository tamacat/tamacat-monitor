import type { ServerRef } from '../../lib/zabbix';

export interface HostGroup {
  groupId: number;
  name: string;
  hostCount: number;
}

/** Host groups are changed by the administrators of the server. */
export const groupServers = (list: ServerRef[]): ServerRef[] => list.filter((s) => s.admin && s.writable);

/** A dialog that changes host groups, shared by the list and the detail page. */
export type GroupChange = { kind: 'create' } | { kind: 'rename' | 'delete'; serverId: number; serverName: string; group: HostGroup };
