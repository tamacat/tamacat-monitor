import { t } from '../lib/boot';
import { isNumeric } from '../lib/values';
import type { Choice } from '@tamacat/svelte-ui/SearchList.svelte';

export interface Item {
  itemId: number;
  hostId: number;
  hostName: string;
  name: string;
  key: string;
  type: number;
  valueType: number;
  delay: string;
  units: string;
  /** 0 enabled, 1 disabled */
  status: number;
  /** 1: not supported */
  state: number;
  error: string;
  lastClock: string | null;
  lastValue: string | null;
}

export interface ItemDetail {
  item: Item;
  history: string;
  trends: string;
  description: string;
  /** not inherited from a template and not discovered */
  editable: boolean;
  tags: { tag: string; value: string }[];
}

export const statusText = (i: Item): string => t(i.status !== 0 ? 'item.status.1' : i.state === 1 ? 'item.state.1' : 'item.status.0');

/** Types that can be created: Zabbix agent, agent (active), trapper. */
export const TYPES = [0, 7, 2];
export const TRAPPER = 2;
export const VALUE_TYPES = [3, 0, 1, 4, 2];

export interface ItemInput {
  host: Choice | null;
  name: string;
  key: string;
  type: number;
  valueType: number;
  delay: string;
  history: string;
  trends: string;
  units: string;
  description: string;
  status: number;
  tags: { tag: string; value: string }[];
}

export const emptyItem = (host: Choice | null): ItemInput =>
  ({ host, name: '', key: '', type: 0, valueType: 3, delay: '1m', history: '31d', trends: '365d', units: '', description: '', status: 0, tags: [] });

export const itemInput = (d: ItemDetail): ItemInput => ({
  host: { value: String(d.item.hostId), label: d.item.hostName },
  name: d.item.name,
  key: d.item.key,
  type: d.item.type,
  valueType: d.item.valueType,
  delay: d.item.delay,
  history: d.history,
  trends: d.trends,
  units: d.item.units,
  description: d.description,
  status: d.item.status,
  tags: d.tags.map((x) => ({ tag: x.tag, value: x.value })),
});

/** Request body of the item write API; fields the type does not use get their neutral value. */
export function itemBody(v: ItemInput) {
  const numeric = isNumeric(v.valueType);
  return {
    hostId: v.host && Number(v.host.value),
    name: v.name,
    key: v.key,
    type: v.type,
    valueType: v.valueType,
    delay: v.type === TRAPPER ? '0' : v.delay,
    history: v.history,
    trends: numeric ? v.trends : '0',
    units: numeric ? v.units : '',
    description: v.description,
    status: v.status,
    tags: v.tags.filter((x) => x.tag.trim() !== ''),
  };
}

/** A dialog that changes items, shared by the list and the detail page. */
export type ItemChange =
  | { kind: 'create'; serverId: number; host: Choice | null }
  | { kind: 'edit'; serverId: number; detail: ItemDetail }
  | { kind: 'delete'; serverId: number; item: Item };
