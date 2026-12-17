import { useEffect, useState } from 'react';
import Box from '@cloudscape-design/components/box';
import Container from '@cloudscape-design/components/container';
import Header from '@cloudscape-design/components/header';
import KeyValuePairs from '@cloudscape-design/components/key-value-pairs';
import Link from '@cloudscape-design/components/link';
import Select from '@cloudscape-design/components/select';
import SpaceBetween from '@cloudscape-design/components/space-between';
import Spinner from '@cloudscape-design/components/spinner';
import StatusIndicator, { type StatusIndicatorProps } from '@cloudscape-design/components/status-indicator';
import Table from '@cloudscape-design/components/table';

import { DataTable } from '../components/DataTable';
import { FetchToolbar, ServerErrors, useServers } from '../components/ServerFilter';
import { api, errorText } from '../lib/api';
import { formatDateTime, t, url } from '../lib/boot';
import { mount } from '../lib/mount';
import { duration, failedServers, flatten, hostHref, query, truncatedServers, type MultiResult, type WithServer } from '../lib/zabbix';
import { Shell, useFlash } from '../shell/Shell';

interface Proxy {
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
  proxyGroupId?: number;
  proxyGroup: string | null;
  hostCount: number;
  itemCount: number;
}

interface ProxyGroup {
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

interface ProxyHost {
  hostId: number;
  host: string;
  name: string;
  status: number;
  viaGroup: boolean;
}

const LIMIT = 1000;

const proxyHref = (serverId: number, proxyId: number) => url(`/proxies?server=${serverId}&id=${proxyId}`);

const stateType = (s: number): StatusIndicatorProps.Type => (s === 2 ? 'success' : s === 1 ? 'error' : 'pending');
const groupStateType = (s: number): StatusIndicatorProps.Type => (s === 3 ? 'success' : s === 1 ? 'error' : s === 2 || s === 4 ? 'warning' : 'pending');
const compatibilityType = (c: number): StatusIndicatorProps.Type => (c === 1 ? 'success' : c === 2 ? 'warning' : c === 3 ? 'error' : 'info');

function ProxyState({ p, zabbixVersion }: { p: Proxy; zabbixVersion?: string }) {
  const estimated = zabbixVersion === '6.0';
  return (
    <span title={estimated ? t('proxy.stateEstimated') : undefined}>
      <StatusIndicator type={stateType(p.state)}>{t(`proxy.state.${p.state}`)}{estimated ? ' *' : ''}</StatusIndicator>
    </span>
  );
}

/** Age of the last access; seconds below one minute ("duration" would show "0m"). */
function lastSeen(p: Proxy): string {
  if (!p.lastAccess) return t('proxy.never');
  const sec = Math.max(0, Math.floor((Date.now() - new Date(p.lastAccess).getTime()) / 1000));
  return t('proxy.ago', { age: sec < 60 ? `${sec}s` : duration(p.lastAccess) });
}

function Version({ p }: { p: Proxy }) {
  if (!p.version) return <>-</>;
  if (p.compatibility === undefined || p.compatibility === 1) return <>{p.version}</>;
  return <StatusIndicator type={compatibilityType(p.compatibility)}>{`${p.version} (${t(`proxy.compatibility.${p.compatibility}`)})`}</StatusIndicator>;
}

const versionText = (p: Proxy) => (p.version ? `${p.version}${p.compatibility !== undefined && p.compatibility !== 1 ? ` (${t(`proxy.compatibility.${p.compatibility}`)})` : ''}` : '');

// ---- detail ----

function ProxyDetailPage({ serverId, proxyId }: { serverId: number; proxyId: number }) {
  const { servers } = useServers((s) => s.admin);
  const [d, setD] = useState<{ proxy: Proxy; hosts: ProxyHost[]; hostLimit: number } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const server = servers.find((s) => s.serverId === serverId);

  useEffect(() => {
    api.get<{ proxy: Proxy; hosts: ProxyHost[]; hostLimit: number }>(`/api/zabbix/servers/${serverId}/proxies/${proxyId}`)
      .then((r) => {
        setD(r);
        document.title = `${r.proxy.name} - ${t('nav.proxies')}`;
      })
      .catch((e) => setError(errorText(e)));
  }, [serverId, proxyId]);

  const p = d?.proxy;
  return (
    <Shell
      active="/proxies"
      breadcrumbs={[
        { text: t('nav.proxies'), href: '/proxies' },
        { text: p?.name ?? '...', href: `/proxies?server=${serverId}&id=${proxyId}` },
      ]}
    >
      <SpaceBetween size="l">
        <Header variant="h1" description={server ? `${server.name} (Zabbix ${server.zabbixVersion})` : undefined}>
          {p?.name ?? t('common.loading')}
        </Header>
        {error && <Box color="text-status-error">{error}</Box>}
        {!d && !error && <Spinner size="large" />}
        {d && p && (
          <>
            <Container header={<Header variant="h2">{t('detail.overview')}</Header>}>
              <KeyValuePairs
                columns={4}
                items={[
                  { label: t('field.state'), value: <ProxyState p={p} zabbixVersion={server?.zabbixVersion} /> },
                  { label: t('proxy.lastSeen'), value: p.lastAccess ? `${lastSeen(p)} (${formatDateTime(p.lastAccess)})` : t('proxy.never') },
                  { label: t('field.mode'), value: t(`proxy.mode.${p.mode}`) },
                  { label: t('field.address'), value: p.address || '-' },
                  { label: t('field.version'), value: <Version p={p} /> },
                  { label: t('proxy.group'), value: p.proxyGroup ?? '-' },
                  { label: t('proxy.hosts'), value: p.hostCount },
                  { label: t('proxy.items'), value: p.itemCount },
                  { label: t('field.description'), value: p.description || '-' },
                ]}
              />
            </Container>
            <Table
              header={<Header variant="h2" counter={`(${p.hostCount})`} description={d.hosts.length >= d.hostLimit ? t('proxy.hostLimit', { limit: d.hostLimit }) : undefined}>{t('proxy.monitoredHosts')}</Header>}
              items={d.hosts}
              trackBy="hostId"
              empty={<Box textAlign="center" color="text-body-secondary">{t('proxy.noHosts')}</Box>}
              columnDefinitions={[
                { id: 'name', header: t('field.name'), cell: (h) => <Link href={hostHref(serverId, h.hostId)}>{h.name}</Link>, isRowHeader: true },
                { id: 'host', header: t('field.hostName'), cell: (h) => h.host },
                { id: 'status', header: t('field.status'), cell: (h) => <StatusIndicator type={h.status === 0 ? 'success' : 'stopped'}>{t(`host.status.${h.status}`)}</StatusIndicator> },
                { id: 'assignment', header: t('field.assignment'), cell: (h) => (h.viaGroup ? t('proxy.viaGroup') : t('proxy.direct')) },
              ]}
            />
          </>
        )}
      </SpaceBetween>
    </Shell>
  );
}

// ---- list ----

function ProxiesPage() {
  const { servers, loading: serversLoading } = useServers((s) => s.admin);
  // ?server= preselects that server (only fetched on Fetch, like the other lists)
  const [selected, setSelected] = useState<number[]>(() => {
    const s = Number(new URLSearchParams(window.location.search).get('server'));
    return Number.isInteger(s) && s > 0 ? [s] : [];
  });
  const [text, setText] = useState('');
  const [mode, setMode] = useState<string>('');
  const [rows, setRows] = useState<WithServer<Proxy>[]>([]);
  const [groups, setGroups] = useState<WithServer<ProxyGroup>[]>([]);
  const [failed, setFailed] = useState<{ serverName: string; error: string }[]>([]);
  const [truncated, setTruncated] = useState<string[]>([]);
  const [loading, setLoading] = useState(false);
  const [flash, push] = useFlash();
  const versionOf = (serverId: number) => servers.find((s) => s.serverId === serverId)?.zabbixVersion;

  // a server the user does not administer (or that does not exist) falls back to "All servers"
  useEffect(() => {
    if (!serversLoading && selected.some((id) => !servers.some((s) => s.serverId === id))) {
      setSelected(selected.filter((id) => servers.some((s) => s.serverId === id)));
    }
  }, [servers, serversLoading]);

  const search = async () => {
    setLoading(true);
    try {
      const [r, g] = await Promise.all([
        api.get<MultiResult<Proxy>>('/api/zabbix/proxies' + query({ q: text, mode, limit: LIMIT }, selected)),
        api.get<MultiResult<ProxyGroup>>('/api/zabbix/proxy-groups' + query({}, selected)),
      ]);
      setRows(flatten(r));
      setGroups(flatten(g));
      setFailed(failedServers(r));
      setTruncated(truncatedServers(r, LIMIT));
    } catch (e) {
      push('error', errorText(e));
    } finally {
      setLoading(false);
    }
  };

  // like the other lists, nothing is read until the user fetches
  const [searched, setSearched] = useState(false);

  const offline = rows.filter((p) => p.state === 1).length;
  const modeOptions = [{ value: '', label: t('proxy.anyMode') }, { value: '0', label: t('proxy.mode.0') }, { value: '1', label: t('proxy.mode.1') }];

  return (
    <Shell active="/proxies" flash={flash} contentType="table" breadcrumbs={[{ text: t('nav.proxies'), href: '/proxies' }]}>
      <SpaceBetween size="l">
        <ServerErrors failed={failed} truncated={truncated} limit={LIMIT} />
        <DataTable
          tableId="proxies"
          title={t('nav.proxies')}
          description={
            <SpaceBetween size="xxs">
              <span>{t('proxy.pageHelp')}</span>
              {offline > 0 && <StatusIndicator type="error">{t('proxy.offlineCount', { count: offline })}</StatusIndicator>}
            </SpaceBetween>
          }
          items={rows}
          loading={loading}
          trackBy={(p) => `${p.serverId}:${p.proxyId}`}
          toolbar={
            <FetchToolbar servers={servers} serversLoading={serversLoading} selected={selected} onSelected={setSelected}
              text={text} onText={setText} placeholder={t('proxy.searchPlaceholder')} loading={loading} onFetch={() => { setSearched(true); void search(); }}>
              <Select options={modeOptions} selectedOption={modeOptions.find((o) => o.value === mode) ?? modeOptions[0]} onChange={(e) => setMode(e.detail.selectedOption.value ?? '')} ariaLabel={t('field.mode')} />
            </FetchToolbar>
          }
          empty={<Box textAlign="center" color="text-body-secondary">{searched ? t('proxy.empty') : t('list.searchFirst')}</Box>}
          defaultSort={{ column: 'state' }}
          columns={[
            { id: 'name', header: t('field.name'), cell: (p) => <Link href={proxyHref(p.serverId, p.proxyId)}>{p.name}</Link>, filterValue: (p) => p.name, isRowHeader: true, width: 220 },
            { id: 'server', header: t('field.server'), cell: (p) => p.serverName, filterValue: (p) => p.serverName, enumerated: true },
            { id: 'state', header: t('field.state'), cell: (p) => <ProxyState p={p} zabbixVersion={versionOf(p.serverId)} />, filterValue: (p) => t(`proxy.state.${p.state}`), sortValue: (p) => [1, 0, 2].indexOf(p.state), enumerated: true, width: 140 },
            { id: 'lastSeen', header: t('proxy.lastSeen'), cell: (p) => <span title={formatDateTime(p.lastAccess)}>{lastSeen(p)}</span>, sortValue: (p) => p.lastAccess ?? '', width: 130 },
            { id: 'mode', header: t('field.mode'), cell: (p) => t(`proxy.mode.${p.mode}`), filterValue: (p) => t(`proxy.mode.${p.mode}`), enumerated: true, width: 120 },
            { id: 'address', header: t('field.address'), cell: (p) => p.address || '-', filterValue: (p) => p.address },
            { id: 'version', header: t('field.version'), cell: (p) => <Version p={p} />, filterValue: versionText, enumerated: true, width: 170 },
            { id: 'group', header: t('proxy.group'), cell: (p) => p.proxyGroup ?? '-', filterValue: (p) => p.proxyGroup ?? '', enumerated: true },
            { id: 'hosts', header: t('proxy.hosts'), cell: (p) => p.hostCount, sortValue: (p) => p.hostCount, width: 110 },
            { id: 'items', header: t('proxy.items'), cell: (p) => p.itemCount, sortValue: (p) => p.itemCount, width: 110 },
            { id: 'description', header: t('field.description'), cell: (p) => p.description, filterValue: (p) => p.description, hidden: true },
          ]}
        />
        {groups.length > 0 && (
          <Table
            header={<Header variant="h2" counter={`(${groups.length})`} description={t('proxy.groupsHelp')}>{t('proxy.groups')}</Header>}
            items={groups}
            trackBy={(g) => `${g.serverId}:${g.proxyGroupId}`}
            wrapLines
            empty={null}
            columnDefinitions={[
              { id: 'name', header: t('field.name'), cell: (g) => g.name, isRowHeader: true },
              { id: 'server', header: t('field.server'), cell: (g) => g.serverName },
              { id: 'state', header: t('field.state'), cell: (g) => <StatusIndicator type={groupStateType(g.state)}>{t(`proxy.groupState.${g.state}`)}</StatusIndicator> },
              { id: 'online', header: t('proxy.onlineProxies'), cell: (g) => `${g.onlineCount} / ${g.proxyCount}` },
              { id: 'minOnline', header: t('proxy.minOnline'), cell: (g) => g.minOnline },
              { id: 'failover', header: t('proxy.failoverDelay'), cell: (g) => g.failoverDelay },
              { id: 'description', header: t('field.description'), cell: (g) => g.description || '-' },
            ]}
          />
        )}
      </SpaceBetween>
    </Shell>
  );
}

const params = new URLSearchParams(window.location.search);
const detailId = params.get('id');
mount(detailId && params.get('server') ? <ProxyDetailPage serverId={Number(params.get('server'))} proxyId={Number(detailId)} /> : <ProxiesPage />);
