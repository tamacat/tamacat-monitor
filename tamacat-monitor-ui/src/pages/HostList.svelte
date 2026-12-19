<script lang="ts">
  import { t, url } from '../lib/boot';
  import { hostHref, label, type WithServer } from '../lib/zabbix';
  import FetchBar from '../app/FetchBar.svelte';
  import { flash } from '../app/flash.svelte.ts';
  import { MultiList } from '../app/multi.svelte.ts';
  import ServerErrors from '../app/ServerErrors.svelte';
  import ServerMultiSelect from '../app/ServerMultiSelect.svelte';
  import { useServers, writableServers } from '../app/servers.svelte.ts';
  import Shell from '../app/Shell.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import Availability from './Availability.svelte';
  import { mainInterface, type Host } from './host-api.ts';
  import HostDialogs from './HostDialogs.svelte';
  import HostStatus from './HostStatus.svelte';

  type Row = WithServer<Host>;

  // ?group=&groupServer= : hosts of one host group (link of the host group list)
  const p = new URLSearchParams(window.location.search);
  const linked = p.get('group') && p.get('groupServer') ? { id: Number(p.get('group')), serverId: Number(p.get('groupServer')), name: p.get('groupName') ?? p.get('group')! } : null;
  const list = new MultiList<Host>('/api/zabbix/hosts', 200);
  let group = $state(linked);
  let servers = $state<number[]>([]);
  let text = $state('');
  let creating = $state(false);
  const canCreate = $derived(writableServers(useServers().list).length > 0);

  const search = () => void list.fetch({ q: text, group: group?.id }, group ? [group.serverId] : servers);

  function clearGroup() {
    group = null;
    list.clear();
    window.history.replaceState(null, '', url('/hosts'));
  }

  // a large Zabbix has tens of thousands of hosts: nothing is read until the user searches, unless the
  // page was opened for one host group
  if (linked) search();

  const columns: Column<Row>[] = [
    { id: 'name', header: t('field.name'), text: (h) => h.name, cell: name, rowHeader: true, width: 240 },
    { id: 'host', header: t('field.hostName'), text: (h) => h.host, hidden: true },
    { id: 'server', header: t('field.server'), text: (h) => h.serverName, enumerated: true },
    { id: 'address', header: t('field.address'), text: (h) => mainInterface(h)?.address ?? '' },
    { id: 'avail', header: t('field.availability'), text: (h) => { const m = mainInterface(h); return m ? label('available', m.available) : ''; }, cell: availability, enumerated: true, width: 130 },
    { id: 'status', header: t('field.status'), text: (h) => t(`host.status.${h.status}`) + (h.maintenance ? ` ${t('host.maintenance')}` : ''), cell: status, enumerated: true },
    { id: 'groups', header: t('field.hostGroups'), text: (h) => h.groups.join(', '), width: 220 },
    { id: 'proxy', header: t('field.proxy'), text: (h) => h.proxy ?? '', enumerated: true },
  ];
</script>

{#snippet name(h: Row)}<a href={hostHref(h.serverId, h.hostId)}>{h.name}</a>{/snippet}
{#snippet availability(h: Row)}<Availability value={mainInterface(h)?.available} />{/snippet}
{#snippet status(h: Row)}<HostStatus host={h} />{/snippet}

<Shell active="/hosts" title={t('nav.hosts')} path={[{ text: t('nav.hosts'), href: '/hosts' }]}>
  {#snippet description()}
    {#if group}{t('host.groupFiltered', { group: group.name })} <button type="button" class="ghost" onclick={clearGroup}>{t('table.clearFilter')}</button>
    {:else}{t('host.pageHelp')}{/if}
  {/snippet}
  {#snippet actions()}{#if canCreate}<button type="button" class="primary" onclick={() => (creating = true)}>{t('host.create')}</button>{/if}{/snippet}
  <ServerErrors failed={list.failed} truncated={list.truncated} limit={list.limit} />
  <DataTable tableId="hosts" rows={list.rows} {columns} loading={list.loading} key={(h) => `${h.serverId}:${h.hostId}`}
    empty={t(list.searched ? 'host.empty' : 'list.searchFirst')} defaultSort={{ column: 'name', descending: false }}>
    {#snippet toolbar()}
      <FetchBar loading={list.loading} onfetch={search}>
        {#if !group}<ServerMultiSelect selected={servers} onchange={(v) => (servers = v)} />{/if}
        <input class="q" type="search" bind:value={text} placeholder={t('host.searchPlaceholder')} aria-label={t('host.searchPlaceholder')} />
      </FetchBar>
    {/snippet}
  </DataTable>
</Shell>
{#if creating}
  <HostDialogs change={{ kind: 'create' }} onclose={() => (creating = false)} ondone={(message) => { creating = false; flash('ok', message); search(); }} />
{/if}

<style>
  .q {
    flex: 0 1 280px;
  }
</style>
