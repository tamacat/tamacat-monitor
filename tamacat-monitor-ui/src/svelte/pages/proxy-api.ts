import { t } from '../../lib/boot';
import { duration } from '../../lib/zabbix';

export interface Proxy {
  proxyId: number;
  name: string;
  /** 0 active, 1 passive */
  mode: number;
  address: string;
  description: string;
  /** 0 unknown, 1 offline, 2 online (Zabbix 6.0: estimated from the last access) */
  state: number;
  lastAccess: string | null;
  version: string | null;
  /** 0 undefined, 1 current, 2 outdated, 3 unsupported (7.0+) */
  compatibility?: number;
  proxyGroup: string | null;
  hostCount: number;
  itemCount: number;
}

export interface ProxyGroup {
  proxyGroupId: number;
  name: string;
  description: string;
  failoverDelay: string;
  minOnline: string;
  /** 0 unknown, 1 offline, 2 recovering, 3 online, 4 degraded */
  state: number;
  proxyCount: number;
  onlineCount: number;
}

/** Age of the last access; seconds below one minute (duration would show "0m"). */
export function lastSeen(p: Proxy): string {
  if (!p.lastAccess) return t('proxy.never');
  const sec = Math.max(0, Math.floor((Date.now() - Date.parse(p.lastAccess)) / 1000));
  return t('proxy.ago', { age: sec < 60 ? `${sec}s` : duration(p.lastAccess) });
}

const unusual = (p: Proxy) => p.compatibility !== undefined && p.compatibility !== 1;

/** "7.0.1", or "6.4.2 (Outdated)" when the server does not match. */
export const versionText = (p: Proxy): string => (p.version ? p.version + (unusual(p) ? ` (${t(`proxy.compatibility.${p.compatibility}`)})` : '') : '');

/** State of the version, or null when there is nothing to point out. */
export const versionTone = (p: Proxy): 'warn' | 'bad' | 'info' | null =>
  !p.version || !unusual(p) ? null : p.compatibility === 2 ? 'warn' : p.compatibility === 3 ? 'bad' : 'info';
