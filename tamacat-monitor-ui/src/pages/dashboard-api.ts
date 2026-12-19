export interface Summary {
  hostsMonitored: number;
  hostsDisabled: number;
  hostsInMaintenance: number;
  hostsUnavailable: number;
  problemsBySeverity: number[];
  problems: number;
  unacknowledged: number;
  itemsEnabled: number;
  itemsUnsupported: number;
}

export interface ServerCard {
  serverId: number;
  name: string;
  zabbixVersion: string | null;
  status: string;
  /** the figures are from an earlier, successful collection */
  stale: boolean;
  summary: Summary | null;
  collectedAt: string | null;
}

export interface Problem {
  eventId: number;
  name: string;
  severity: number;
  clock: string;
  acknowledged: boolean;
  hosts: string[];
}
