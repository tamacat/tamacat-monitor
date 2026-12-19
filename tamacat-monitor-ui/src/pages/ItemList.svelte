<script lang="ts">
  import { formatDateTime, t } from '../lib/boot';
  import { formatValue, isNumeric } from '../lib/values';
  import { hostHref, itemHref, label, resolveHosts } from '../lib/zabbix';
  import FetchBar from '../app/FetchBar.svelte';
  import { flash } from '../app/flash.svelte.ts';
  import { PagedList } from '../app/paged.svelte.ts';
  import ServerErrors from '../app/ServerErrors.svelte';
  import { useServers, writableServers } from '../app/servers.svelte.ts';
  import ServerSelect from '../app/ServerSelect.svelte';
  import Shell from '../app/Shell.svelte';
  import DataTable from '@tamacat/svelte-ui/DataTable.svelte';
  import type { Choice } from '@tamacat/svelte-ui/SearchList.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import { statusText, type Item } from './item-api.ts';
  import ItemDialogs from './ItemDialogs.svelte';
  import ItemStatus from './ItemStatus.svelte';

  // ?server= with &host= : links from the host pages
  const params = new URLSearchParams(window.location.search);
  const servers = useServers();
  const list = new PagedList<Item>('items', 1000);
  let server = $state(Number(params.get('server')) || null);
  let host = $state.raw<Choice | null>(Number(params.get('host')) ? { value: params.get('host')!, label: params.get('host')! } : null);
  let text = $state('');
  let creating = $state(false);
  const canCreate = $derived(writableServers(servers.list).some((s) => s.serverId === server));
  /** server of the rows shown */
  const of = $derived(list.server ?? 0);

  function search() {
    if (server !== null) void list.fetch(server, { host: host?.value, q: text });
  }

  function chooseServer(id: number) {
    server = id;
    // the host is one of the other server
    host = null;
    list.clear();
    window.history.replaceState(null, '', `?server=${id}`);
  }

  // a large Zabbix has millions of items: nothing is read until the user searches, unless the page was
  // opened for one host
  if (params.get('server') && params.get('host')) {
    search();
    void resolveHosts(Number(params.get('server')))([params.get('host')!]).then(([h]) => {
      if (h && host?.value === h.value) host = h;
    });
  }

  const value = (i: Item) => formatValue(i.lastValue, i.valueType, i.units);
  const columns: Column<Item>[] = [
    { id: 'host', header: t('field.host'), text: (i) => i.hostName, cell: hostCell, enumerated: true },
    { id: 'name', header: t('field.name'), text: (i) => i.name, cell: name, rowHeader: true, width: 260 },
    { id: 'key', header: t('field.key'), text: (i) => i.key, cell: code, width: 220 },
    { id: 'value', header: t('field.lastValue'), text: value, sort: (i) => (isNumeric(i.valueType) && i.lastValue !== null ? Number(i.lastValue) : value(i)) },
    { id: 'clock', header: t('field.lastCheck'), text: (i) => formatDateTime(i.lastClock), sort: (i) => i.lastClock ?? '', width: 170 },
    { id: 'type', header: t('field.type'), text: (i) => label('itemType', i.type), enumerated: true },
    { id: 'delay', header: t('field.interval'), text: (i) => i.delay, enumerated: true, width: 110 },
    { id: 'status', header: t('field.status'), text: statusText, cell: status, enumerated: true, width: 130 },
  ];
</script>

{#snippet hostCell(i: Item)}<a href={hostHref(of, i.hostId)}>{i.hostName}</a>{/snippet}
{#snippet name(i: Item)}<a href={itemHref(of, i.itemId)}>{i.name}</a>{/snippet}
{#snippet code(i: Item)}<code>{i.key}</code>{/snippet}
{#snippet status(i: Item)}<ItemStatus item={i} />{/snippet}

<Shell active="/items" title={t('nav.items')}
  path={[{ text: t('nav.items'), href: server ? `/items?server=${server}` : '/items' }, ...(host ? [{ text: host.label, href: '' }] : [])]}>
  {#snippet description()}{host ? t('item.hostFiltered', { host: host.label }) : t('item.pageHelp')}{/snippet}
  {#snippet actions()}{#if canCreate}<button type="button" class="primary" onclick={() => (creating = true)}>{t('item.create')}</button>{/if}{/snippet}
  <ServerErrors truncated={list.rows.length >= list.limit ? [servers.list.find((s) => s.serverId === of)?.name ?? ''] : []} limit={list.limit} />
  <DataTable tableId="items" rows={list.rows} {columns} loading={list.loading} key={(i) => String(i.itemId)} defaultSort={{ column: 'host', descending: false }}
    empty={t(server === null ? 'filter.chooseServer' : list.server !== null ? 'item.empty' : 'list.searchFirst')}>
    {#snippet toolbar()}
      <FetchBar loading={list.loading} disabled={server === null} onfetch={search}>
        <ServerSelect servers={servers.list} value={server} onchange={chooseServer} />
        <input type="search" bind:value={text} placeholder={t('item.searchPlaceholder')} aria-label={t('item.searchPlaceholder')} />
      </FetchBar>
    {/snippet}
  </DataTable>
</Shell>
{#if creating && server !== null}
  <ItemDialogs change={{ kind: 'create', serverId: server, host }} onclose={() => (creating = false)} ondone={(message) => { creating = false; flash('ok', message); search(); }} />
{/if}
