import type { Choice } from '@tamacat/svelte-ui/SearchList.svelte';

export interface HostInterface {
  type: number;
  main: boolean;
  address: string;
  useIp: boolean;
  ip: string;
  dns: string;
  port: string;
  available: number;
  error: string;
}

export interface Host {
  hostId: number;
  host: string;
  name: string;
  status: number;
  maintenance: boolean;
  proxy: string | null;
  groups: string[];
  groupIds: number[];
  interfaces: HostInterface[];
}

export interface HostDetail {
  host: Host;
  description: string;
  tags: { tag: string; value: string }[];
  templates: string[];
  itemCount: number;
  triggerCount: number;
  problemCount: number;
}

export const mainInterface = (h: Host): HostInterface | undefined => h.interfaces.find((i) => i.main) ?? h.interfaces[0];

export interface HostInput {
  host: string;
  name: string;
  description: string;
  status: number;
  groups: Choice[];
  tags: { tag: string; value: string }[];
  useIp: boolean;
  ip: string;
  dns: string;
  port: string;
}

export const emptyHost = (): HostInput =>
  ({ host: '', name: '', description: '', status: 0, groups: [], tags: [], useIp: true, ip: '', dns: '', port: '10050' });

/** The input to edit a host; {@code groups} are its host groups with their names. */
export function hostInput(d: HostDetail, groups: Choice[]): HostInput {
  const agent = d.host.interfaces.find((i) => i.main && i.type === 1);
  return {
    host: d.host.host,
    name: d.host.name,
    description: d.description,
    status: d.host.status,
    groups,
    tags: d.tags.map((x) => ({ tag: x.tag, value: x.value })),
    useIp: agent?.useIp ?? true,
    ip: agent?.ip ?? '',
    dns: agent?.dns ?? '',
    port: agent?.port ?? '10050',
  };
}

/** Request body of the host write API. */
export const hostBody = (v: HostInput) => ({
  host: v.host,
  name: v.name,
  description: v.description,
  status: v.status,
  groupIds: v.groups.map((g) => Number(g.value)),
  tags: v.tags.filter((x) => x.tag.trim() !== ''),
  interface: v.ip || v.dns ? { type: 1, useIp: v.useIp, ip: v.ip, dns: v.dns, port: v.port } : null,
});

/** A dialog that changes hosts, shared by the list and the detail page. */
export type HostChange =
  | { kind: 'create' }
  | { kind: 'edit'; serverId: number; detail: HostDetail; groups: Choice[] }
  | { kind: 'delete'; serverId: number; serverName: string; host: Host }
  | { kind: 'templates'; serverId: number; host: Host };
