<script lang="ts">
  import { t, url } from '../lib/boot';
  import type { WithServer } from '../lib/zabbix';
  import FetchBar from '../app/FetchBar.svelte';
  import { flash } from '../app/flash.svelte.ts';
  import { MultiList } from '../app/multi.svelte.ts';
  import ServerErrors from '../app/ServerErrors.svelte';
  import ServerMultiSelect from '../app/ServerMultiSelect.svelte';
  import { useServers } from '../app/servers.svelte.ts';
  import Shell from '../app/Shell.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import { groupServers, type HostGroup } from './group-api.ts';
  import HostGroupDialogs from './HostGroupDialogs.svelte';

  type Row = WithServer<HostGroup>;

  // host groups can be thousands: nothing is read until the user searches
  const list = new MultiList<HostGroup>('/api/zabbix/hostgroups', 500);
  let servers = $state<number[]>([]);
  let text = $state('');
  let creating = $state(false);
  const canCreate = $derived(groupServers(useServers().list).length > 0);
  const search = () => void list.fetch({ q: text }, servers);

  const columns: Column<Row>[] = [
    { id: 'name', header: t('field.name'), text: (g) => g.name, cell: name, rowHeader: true, width: 320 },
    { id: 'server', header: t('field.server'), text: (g) => g.serverName, enumerated: true },
    { id: 'hosts', header: t('nav.hosts'), text: (g) => String(g.hostCount), cell: hosts, filter: false, sort: (g) => g.hostCount, width: 110 },
  ];
</script>

{#snippet name(g: Row)}<a href={url(`/hostgroups?server=${g.serverId}&id=${g.groupId}`)}>{g.name}</a>{/snippet}
{#snippet hosts(g: Row)}{#if g.hostCount > 0}<a href={url(`/hosts?group=${g.groupId}&groupServer=${g.serverId}&groupName=${encodeURIComponent(g.name)}`)}>{g.hostCount}</a>{:else}0{/if}{/snippet}

<Shell active="/hostgroups" title={t('nav.hostgroups')} path={[{ text: t('nav.hostgroups'), href: '/hostgroups' }]}>
  {#snippet description()}{t('hostgroup.pageHelp')}{/snippet}
  {#snippet actions()}{#if canCreate}<button type="button" class="primary" onclick={() => (creating = true)}>{t('hostgroup.create')}</button>{/if}{/snippet}
  <ServerErrors failed={list.failed} truncated={list.truncated} limit={list.limit} />
  <DataTable tableId="hostgroups" rows={list.rows} {columns} loading={list.loading} key={(g) => `${g.serverId}:${g.groupId}`}
    empty={t(list.searched ? 'hostgroup.empty' : 'list.searchFirst')} defaultSort={{ column: 'name', descending: false }}>
    {#snippet toolbar()}
      <FetchBar loading={list.loading} onfetch={search}>
        <ServerMultiSelect selected={servers} onchange={(v) => (servers = v)} />
        <input type="search" bind:value={text} placeholder={t('hostgroup.searchPlaceholder')} aria-label={t('hostgroup.searchPlaceholder')} />
      </FetchBar>
    {/snippet}
  </DataTable>
</Shell>
{#if creating}
  <HostGroupDialogs change={{ kind: 'create' }} onclose={() => (creating = false)} ondone={(message) => { creating = false; flash('ok', message); search(); }} />
{/if}
