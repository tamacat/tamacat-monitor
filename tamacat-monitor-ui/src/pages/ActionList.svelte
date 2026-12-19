<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { t } from '../lib/boot';
  import { actionHref, label, query } from '../lib/zabbix';
  import FetchBar from '../app/FetchBar.svelte';
  import { flash } from '../app/flash.svelte.ts';
  import { useServers } from '../app/servers.svelte.ts';
  import ServerSelect from '../app/ServerSelect.svelte';
  import Shell from '../app/Shell.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import { statusText, type Action } from './action-api.ts';
  import ActionDialogs from './ActionDialogs.svelte';
  import ActionStatus from './ActionStatus.svelte';

  const servers = useServers();
  const admin = $derived(servers.list.filter((s) => s.admin));
  let chosen = $state(Number(new URLSearchParams(window.location.search).get('server')) || null);
  const server = $derived(admin.find((s) => s.serverId === chosen));
  let source = $state('0');
  let rows = $state.raw<Action[]>([]);
  let loading = $state(false);
  // nothing is read until the user fetches
  let searched = $state(false);
  let creating = $state(false);
  let seq = 0;

  async function search() {
    if (!server) return;
    const n = ++seq;
    searched = loading = true;
    try {
      const r = await api.get<Action[]>(`/api/zabbix/servers/${server.serverId}/actions` + query({ eventsource: source }));
      if (n === seq) rows = r;
    } catch (e) {
      if (n !== seq) return;
      flash('bad', errorText(e));
      rows = [];
    } finally {
      if (n === seq) loading = false;
    }
  }

  function chooseServer(id: number) {
    seq++;
    chosen = id;
    rows = [];
    searched = loading = false;
    window.history.replaceState(null, '', `?server=${id}`);
  }

  const columns: Column<Action>[] = [
    { id: 'name', header: t('field.name'), text: (a) => a.name, cell: name, rowHeader: true, width: 280 },
    { id: 'source', header: t('field.eventSource'), text: (a) => label('eventSource', a.eventSource), enumerated: true },
    { id: 'status', header: t('field.status'), text: statusText, cell: status, enumerated: true, width: 110 },
    { id: 'conditions', header: t('action.conditions'), text: (a) => String(a.conditionCount), filter: false, sort: (a) => a.conditionCount, width: 100 },
    { id: 'operations', header: t('action.operations'), text: (a) => String(a.operationCount), filter: false, sort: (a) => a.operationCount, width: 100 },
    { id: 'esc', header: t('field.escPeriod'), text: (a) => a.escPeriod, enumerated: true },
  ];
</script>

{#snippet name(a: Action)}<a href={actionHref(chosen ?? 0, a.actionId)}>{a.name}</a>{/snippet}
{#snippet status(a: Action)}<ActionStatus action={a} />{/snippet}

<Shell active="/actions" title={t('nav.actions')} path={[{ text: t('nav.actions'), href: '/actions' }]}>
  {#snippet description()}{t('action.pageHelp')}{/snippet}
  {#snippet actions()}{#if server?.writable}<button type="button" class="primary" onclick={() => (creating = true)}>{t('actionForm.create')}</button>{/if}{/snippet}
  <DataTable tableId="actions" {rows} {columns} {loading} key={(a) => String(a.actionId)} defaultSort={{ column: 'name', descending: false }}
    empty={t(servers.loading ? 'common.loading' : admin.length === 0 ? 'action.noServer' : !server ? 'filter.chooseServer' : searched ? 'action.empty' : 'list.searchFirst')}>
    {#snippet toolbar()}
      <FetchBar {loading} disabled={!server} onfetch={search}>
        <ServerSelect servers={admin} value={server?.serverId ?? null} onchange={chooseServer} />
        <select bind:value={source} aria-label={t('field.eventSource')}>
          <option value="">{t('filter.anySource')}</option>
          {#each [0, 1, 2, 3, 4] as s (s)}<option value={String(s)}>{label('eventSource', s)}</option>{/each}
        </select>
      </FetchBar>
    {/snippet}
  </DataTable>
</Shell>
{#if creating && server}
  <ActionDialogs {server} change={{ kind: 'create' }} onclose={() => (creating = false)} ondone={(message) => { creating = false; flash('ok', message); void search(); }} />
{/if}
