<script lang="ts">
  import { errorText } from '../lib/api';
  import { formatDateTime, t } from '../lib/boot';
  import { formatChange, formatValue, historyHref, isNumeric, MAX_ITEMS } from '../lib/values';
  import { hostHref, itemHref, resolveHostGroups, searchHostGroups } from '../lib/zabbix';
  import FetchBar from '../app/FetchBar.svelte';
  import { PagedList } from '../app/paged.svelte.ts';
  import { useServers } from '../app/servers.svelte.ts';
  import ServerErrors from '../app/ServerErrors.svelte';
  import ServerSelect from '../app/ServerSelect.svelte';
  import Shell from '../app/Shell.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import RemoteSelect from '@tamacat/svelte-ui/RemoteSelect.svelte';
  import type { Choice } from '@tamacat/svelte-ui/SearchList.svelte';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import { readStore, writeStore, type Column } from '@tamacat/svelte-ui/table';

  interface Latest {
    itemId: number;
    hostId: number;
    hostName: string;
    name: string;
    key: string;
    valueType: number;
    units: string;
    delay: string;
    state: number;
    error: string;
    tags: { tag: string; value: string }[];
    lastClock: string | null;
    lastValue: string | null;
    prevValue: string | null;
  }

  const REFRESH_KEY = 'latest.refresh';

  // ?server= with &host= or &group= : links from other pages
  const params = new URLSearchParams(window.location.search);
  const servers = useServers();
  let server = $state(Number(params.get('server')) || null);
  const hostId = Number(params.get('host')) || null;
  let group = $state.raw<Choice | null>(params.get('group') ? { value: params.get('group')!, label: params.get('group')! } : null);
  let text = $state('');
  let tag = $state('');
  let withData = $state(true);
  let refresh = $state(readStore(REFRESH_KEY, 60));

  const list = new PagedList<Latest>('latest', 2000);
  let keys = $state.raw<string[]>([]);

  const key = (i: Latest) => String(i.itemId);
  const shown = $derived(withData ? list.rows.filter((r) => r.lastValue !== null) : list.rows);
  const selected = $derived(shown.filter((r) => keys.includes(key(r))));
  const ids = $derived(selected.map((r) => r.itemId));
  const tooMany = $derived(selected.length > MAX_ITEMS);
  const numeric = $derived(selected.every((r) => isNumeric(r.valueType)));
  const hostName = $derived(hostId ? list.rows[0]?.hostName ?? String(hostId) : '');
  /** server of the rows shown */
  const of = $derived(list.server ?? 0);

  function search() {
    if (server !== null) void list.fetch(server, { group: group?.value, host: hostId, q: text, tag });
  }

  function chooseServer(id: number) {
    server = id;
    group = null;
    keys = [];
    list.clear();
    window.history.replaceState(null, '', `?server=${id}`);
  }

  // a large Zabbix has millions of items: nothing is read until the user searches, unless the page was
  // opened for one host or host group
  if (hostId || params.get('group')) search();
  if (params.get('server') && params.get('group')) {
    void resolveHostGroups(Number(params.get('server')))([params.get('group')!]).then(([g]) => {
      if (g && group?.value === g.value) group = g;
    });
  }

  $effect(() => {
    writeStore(REFRESH_KEY, refresh);
    if (refresh <= 0) return;
    const id = setInterval(() => void list.refresh(), refresh * 1000);
    return () => clearInterval(id);
  });

  const value = (i: Latest) => formatValue(i.lastValue, i.valueType, i.units);
  const columns: Column<Latest>[] = [
    { id: 'host', header: t('field.host'), text: (i) => i.hostName, cell: host, enumerated: true },
    { id: 'name', header: t('field.name'), text: (i) => i.name, cell: name, rowHeader: true, width: 280 },
    { id: 'key', header: t('field.key'), text: (i) => i.key, cell: code, width: 220, hidden: true },
    { id: 'clock', header: t('field.lastCheck'), text: (i) => formatDateTime(i.lastClock), sort: (i) => i.lastClock ?? '', width: 170 },
    { id: 'value', header: t('field.lastValue'), text: (i) => (i.state === 1 ? t('item.state.1') : value(i)), cell: lastValue, sort: (i) => (isNumeric(i.valueType) && i.lastValue !== null ? Number(i.lastValue) : value(i)) },
    { id: 'change', header: t('latest.change'), text: (i) => formatChange(i.lastValue, i.prevValue, i.valueType, i.units), filter: false, sort: (i) => (i.lastValue !== null && i.prevValue !== null && isNumeric(i.valueType) ? Number(i.lastValue) - Number(i.prevValue) : 0), width: 120 },
    { id: 'tags', header: t('field.tags'), text: (i) => i.tags.map((x) => (x.value ? `${x.tag}: ${x.value}` : x.tag)).join(', '), width: 220 },
    { id: 'delay', header: t('field.interval'), text: (i) => i.delay, enumerated: true, width: 110, hidden: true },
    { id: 'links', header: t('latest.history'), text: () => '', cell: links, filter: false, sort: false, width: 130 },
  ];
</script>

{#snippet host(i: Latest)}<a href={hostHref(of, i.hostId)}>{i.hostName}</a>{/snippet}
{#snippet name(i: Latest)}<a href={itemHref(of, i.itemId)}>{i.name}</a>{/snippet}
{#snippet code(i: Latest)}<code>{i.key}</code>{/snippet}
{#snippet lastValue(i: Latest)}
  {#if i.state === 1}<span title={i.error}><Status tone="bad">{t('item.state.1')}</Status></span>{:else}<span title={i.lastValue}>{value(i)}</span>{/if}
{/snippet}
{#snippet links(i: Latest)}
  {#if isNumeric(i.valueType)}<a href={historyHref(of, [i.itemId], 'graph')}>{t('latest.graph')}</a>&ensp;{/if}<a href={historyHref(of, [i.itemId], 'values')}>{t('latest.history')}</a>
{/snippet}

<Shell active="/latest" title={t('nav.latest')}
  path={[{ text: t('nav.latest'), href: server ? `/latest?server=${server}` : '/latest' }, ...(hostId ? [{ text: hostName, href: '' }] : [])]}>
  {#snippet description()}{hostId ? t('item.hostFiltered', { host: hostName }) : t('latest.pageHelp')}{/snippet}
  {#snippet actions()}
    {#if tooMany}<span class="warn">{t('latest.maxItems', { max: MAX_ITEMS })}</span>
    {:else if !numeric}<span class="muted">{t('latest.notNumeric')}</span>{/if}
    {#if selected.length > 0 && !tooMany}<a class="button" href={historyHref(of, ids, 'values')}>{t('latest.history')}</a>
    {:else}<button type="button" disabled>{t('latest.history')}</button>{/if}
    {#if selected.length > 0 && !tooMany && numeric}<a class="button primary" href={historyHref(of, ids, 'graph')}>{t('latest.graph')}</a>
    {:else}<button type="button" class="primary" disabled>{t('latest.graph')}</button>{/if}
  {/snippet}
  <ServerErrors truncated={list.rows.length >= list.limit ? [servers.list.find((s) => s.serverId === of)?.name ?? ''] : []} limit={list.limit} />
  <DataTable tableId="latest" rows={shown} {columns} loading={list.loading} {key} selected={keys} onselect={(k) => (keys = k)} defaultSort={{ column: 'host', descending: false }}
    empty={t(server === null ? 'filter.chooseServer' : list.server !== null ? 'latest.empty' : 'list.searchFirst')}>
    {#snippet toolbar()}
      <FetchBar loading={list.loading} disabled={server === null} onfetch={search}>
        <ServerSelect servers={servers.list} value={server} onchange={chooseServer} />
        {#if !hostId}
          <!-- host groups can be many: searched on the server -->
          <RemoteSelect label={t('field.hostGroups')} placeholder={t('latest.allGroups')} value={group} onchange={(g) => (group = g)} search={searchHostGroups(server ?? 0)} disabled={server === null} clearable {errorText} />
        {/if}
        <input type="search" bind:value={text} placeholder={t('latest.searchPlaceholder')} aria-label={t('latest.searchPlaceholder')} />
        <input type="search" bind:value={tag} placeholder={t('latest.tagPlaceholder')} aria-label={t('latest.tagPlaceholder')} />
      </FetchBar>
      <div class="row">
        <label class="check"><input type="checkbox" bind:checked={withData} />{t('latest.withData')}</label>
        <select bind:value={refresh} aria-label={t('latest.refresh')}>{#each [0, 30, 60, 300] as s (s)}<option value={s}>{t(`latest.refresh.${s}`)}</option>{/each}</select>
        {#if list.updated}<span class="muted small">{t('latest.updated', { time: formatDateTime(list.updated) })}</span>{/if}
      </div>
    {/snippet}
  </DataTable>
</Shell>

<style>
  .warn {
    color: var(--warn);
  }
</style>
