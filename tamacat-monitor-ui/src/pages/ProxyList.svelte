<script lang="ts">
  import { api } from '../lib/api';
  import { formatDateTime, t, url } from '../lib/boot';
  import { flatten, query, type MultiResult, type WithServer } from '../lib/zabbix';
  import FetchBar from '../app/FetchBar.svelte';
  import { MultiList } from '../app/multi.svelte.ts';
  import { useServers } from '../app/servers.svelte.ts';
  import ServerErrors from '../app/ServerErrors.svelte';
  import ServerMultiSelect from '../app/ServerMultiSelect.svelte';
  import Shell from '../app/Shell.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import SimpleTable from '@tamacat/svelte-ui/SimpleTable.svelte';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import { lastSeen, versionText, type Proxy, type ProxyGroup } from './proxy-api.ts';
  import ProxyState from './ProxyState.svelte';
  import ProxyVersion from './ProxyVersion.svelte';

  type Row = WithServer<Proxy>;
  type GroupRow = WithServer<ProxyGroup>;

  const servers = useServers();
  const list = new MultiList<Proxy>('/api/zabbix/proxies', 1000);
  // ?server= chooses that server (read only on Fetch, like the other lists)
  let chosen = $state.raw([Number(new URLSearchParams(window.location.search).get('server'))].filter((n) => n > 0));
  // a server the user does not administer, or that does not exist, is left out
  const selected = $derived(servers.loading ? chosen : chosen.filter((id) => servers.list.some((s) => s.serverId === id && s.admin)));
  let text = $state('');
  let mode = $state('');
  let groups = $state.raw<GroupRow[]>([]);
  const offline = $derived(list.rows.filter((p) => p.state === 1).length);
  const versionOf = (serverId: number) => servers.list.find((s) => s.serverId === serverId)?.zabbixVersion;

  function search() {
    void list.fetch({ q: text, mode }, selected);
    // the groups only add to the list, which shows the errors of the servers
    api.get<MultiResult<ProxyGroup>>('/api/zabbix/proxy-groups' + query({}, selected)).then((r) => (groups = flatten(r)), () => (groups = []));
  }

  const columns: Column<Row>[] = [
    { id: 'name', header: t('field.name'), text: (p) => p.name, cell: name, rowHeader: true, width: 220 },
    { id: 'server', header: t('field.server'), text: (p) => p.serverName, enumerated: true },
    { id: 'state', header: t('field.state'), text: (p) => t(`proxy.state.${p.state}`), cell: proxyState, sort: (p) => [1, 0, 2].indexOf(p.state), enumerated: true, width: 140 },
    { id: 'lastSeen', header: t('proxy.lastSeen'), text: lastSeen, cell: seen, filter: false, sort: (p) => p.lastAccess ?? '', width: 130 },
    { id: 'mode', header: t('field.mode'), text: (p) => t(`proxy.mode.${p.mode}`), enumerated: true, width: 120 },
    { id: 'address', header: t('field.address'), text: (p) => p.address || '-' },
    { id: 'version', header: t('field.version'), text: versionText, cell: version, enumerated: true, width: 170 },
    { id: 'group', header: t('proxy.group'), text: (p) => p.proxyGroup ?? '-', enumerated: true },
    { id: 'hosts', header: t('proxy.hosts'), text: (p) => String(p.hostCount), filter: false, sort: (p) => p.hostCount, width: 110 },
    { id: 'items', header: t('proxy.items'), text: (p) => String(p.itemCount), filter: false, sort: (p) => p.itemCount, width: 110 },
    { id: 'description', header: t('field.description'), text: (p) => p.description, hidden: true },
  ];
  const groupColumns: Column<GroupRow>[] = [
    { id: 'name', header: t('field.name'), text: (g) => g.name, rowHeader: true },
    { id: 'server', header: t('field.server'), text: (g) => g.serverName },
    { id: 'state', header: t('field.state'), text: (g) => t(`proxy.groupState.${g.state}`), cell: groupState },
    { id: 'online', header: t('proxy.onlineProxies'), text: (g) => `${g.onlineCount} / ${g.proxyCount}` },
    { id: 'minOnline', header: t('proxy.minOnline'), text: (g) => g.minOnline },
    { id: 'failover', header: t('proxy.failoverDelay'), text: (g) => g.failoverDelay },
    { id: 'description', header: t('field.description'), text: (g) => g.description || '-' },
  ];
</script>

{#snippet name(p: Row)}<a href={url(`/proxies?server=${p.serverId}&id=${p.proxyId}`)}>{p.name}</a>{/snippet}
{#snippet proxyState(p: Row)}<ProxyState value={p.state} zabbixVersion={versionOf(p.serverId)} />{/snippet}
{#snippet seen(p: Row)}<span title={formatDateTime(p.lastAccess)}>{lastSeen(p)}</span>{/snippet}
{#snippet version(p: Row)}<ProxyVersion {p} />{/snippet}
{#snippet groupState(g: GroupRow)}<Status tone={g.state === 3 ? 'ok' : g.state === 1 ? 'bad' : g.state === 0 ? 'off' : 'warn'}>{t(`proxy.groupState.${g.state}`)}</Status>{/snippet}

<Shell active="/proxies" title={t('nav.proxies')} path={[{ text: t('nav.proxies'), href: '/proxies' }]}>
  {#snippet description()}{t('proxy.pageHelp')} {#if offline > 0}<Status tone="bad">{t('proxy.offlineCount', { count: offline })}</Status>{/if}{/snippet}
  <ServerErrors failed={list.failed} truncated={list.truncated} limit={list.limit} />
  <DataTable tableId="proxies" rows={list.rows} {columns} loading={list.loading} key={(p) => `${p.serverId}:${p.proxyId}`}
    empty={t(list.searched ? 'proxy.empty' : 'list.searchFirst')} defaultSort={{ column: 'state', descending: false }}>
    {#snippet toolbar()}
      <FetchBar loading={list.loading} onfetch={search}>
        <ServerMultiSelect {selected} onchange={(v) => (chosen = v)} only={(s) => s.admin} />
        <select bind:value={mode} aria-label={t('field.mode')}>
          <option value="">{t('proxy.anyMode')}</option>
          {#each ['0', '1'] as m (m)}<option value={m}>{t(`proxy.mode.${m}`)}</option>{/each}
        </select>
        <input type="search" bind:value={text} placeholder={t('proxy.searchPlaceholder')} aria-label={t('proxy.searchPlaceholder')} />
      </FetchBar>
    {/snippet}
  </DataTable>
  {#if groups.length > 0}
    <Section title={t('proxy.groups')} count={groups.length} help={t('proxy.groupsHelp')}>
      <SimpleTable rows={groups} columns={groupColumns}>{#snippet empty()}-{/snippet}</SimpleTable>
    </Section>
  {/if}
</Shell>
