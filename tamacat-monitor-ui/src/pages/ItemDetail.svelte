<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { formatDateTime, t, url } from '../lib/boot';
  import { formatValue, historyHref, isNumeric } from '../lib/values';
  import { hostHref, label } from '../lib/zabbix';
  import { flash, flashNextPage } from '../app/flash.svelte.ts';
  import { useServers, writableServers } from '../app/servers.svelte.ts';
  import Shell from '../app/Shell.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import Menu from '@tamacat/svelte-ui/Menu.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import SimpleTable from '@tamacat/svelte-ui/SimpleTable.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import type { ItemChange, ItemDetail } from './item-api.ts';
  import ItemDialogs from './ItemDialogs.svelte';
  import ItemStatus from './ItemStatus.svelte';

  let { serverId, itemId }: { serverId: number; itemId: number } = $props();

  const servers = useServers();
  const server = $derived(servers.list.find((s) => s.serverId === serverId));
  const writable = $derived(writableServers(servers.list).some((s) => s.serverId === serverId));
  let detail = $state.raw<ItemDetail | null>(null);
  let error = $state('');
  let change = $state.raw<ItemChange | null>(null);
  const i = $derived(detail?.item);

  async function load() {
    try {
      detail = await api.get<ItemDetail>(`/api/zabbix/servers/${serverId}/items/${itemId}`);
      document.title = `${detail.item.name} - ${t('nav.items')}`;
    } catch (e) {
      error = errorText(e);
    }
  }
  $effect(() => void load());

  function done(message: string) {
    if (change?.kind === 'delete') {
      flashNextPage('success', message);
      window.location.href = url(`/items?server=${serverId}&host=${change.item.hostId}`);
      return;
    }
    change = null;
    flash('ok', message);
    void load();
  }

  const tagColumns: Column<ItemDetail['tags'][number]>[] = [
    { id: 'tag', header: t('field.tag'), text: (x) => x.tag },
    { id: 'value', header: t('field.value'), text: (x) => x.value },
  ];
</script>

<Shell active="/items" title={i?.name ?? t(error ? 'nav.items' : 'common.loading')}
  path={[{ text: t('nav.items'), href: `/items?server=${serverId}` }, ...(i ? [{ text: i.hostName, href: `/items?server=${serverId}&host=${i.hostId}` }] : []), { text: i?.name ?? '...', href: '' }]}>
  {#snippet description()}{#if i}<code>{i.key}</code>{/if}{/snippet}
  {#snippet actions()}
    {#if detail && i}
      {@const d = detail}
      {#if i.status === 0}
        {#if isNumeric(i.valueType)}<a class="button" href={historyHref(serverId, [i.itemId], 'graph')}>{t('latest.graph')}</a>{/if}
        <a class="button" href={historyHref(serverId, [i.itemId], 'values')}>{t('latest.history')}</a>
      {/if}
      <a class="button" href={hostHref(serverId, i.hostId)}>{t('item.showHost')}</a>
      {#if writable && d.editable}
        <Menu align="end" items={[{ id: 'delete', text: t('action.delete') }]} onselect={() => (change = { kind: 'delete', serverId, item: d.item })}>
          {#snippet trigger()}{t('table.actions')}<Icon name="down" />{/snippet}
        </Menu>
        <button type="button" class="primary" onclick={() => (change = { kind: 'edit', serverId, detail: d })}>{t('action.edit')}</button>
      {/if}
    {/if}
  {/snippet}
  {#if error}<Alert tone="bad">{error}</Alert>{:else if !detail}<Spinner />{/if}
  {#if detail && i}
    {#if writable && !detail.editable}<Alert>{t('item.notEditable')}</Alert>{/if}
    <Section title={t('detail.overview')}>
      <dl class="facts">
        <div><dt>{t('field.host')}</dt><dd><a href={hostHref(serverId, i.hostId)}>{i.hostName}</a></dd></div>
        <div><dt>{t('field.server')}</dt><dd>{server?.name ?? '-'}</dd></div>
        <div><dt>{t('field.type')}</dt><dd>{label('itemType', i.type)}</dd></div>
        <div><dt>{t('field.valueType')}</dt><dd>{label('valueType', i.valueType)}</dd></div>
        <div><dt>{t('field.status')}</dt><dd><ItemStatus item={i} /></dd></div>
        <div><dt>{t('field.interval')}</dt><dd>{i.delay || '-'}</dd></div>
        <div><dt>{t('field.history')}</dt><dd>{detail.history}</dd></div>
        <div><dt>{t('field.trends')}</dt><dd>{detail.trends || '-'}</dd></div>
        <div><dt>{t('field.lastValue')}</dt><dd title={i.lastValue}>{formatValue(i.lastValue, i.valueType, i.units)}</dd></div>
        <div><dt>{t('field.lastCheck')}</dt><dd>{formatDateTime(i.lastClock)}</dd></div>
        <div><dt>{t('field.units')}</dt><dd>{i.units || '-'}</dd></div>
        <div><dt>{t('dashboard.error')}</dt><dd>{i.error || '-'}</dd></div>
        <div><dt>{t('field.description')}</dt><dd>{detail.description || '-'}</dd></div>
      </dl>
    </Section>
    <Section title={t('field.tags')} count={detail.tags.length}>
      <SimpleTable rows={detail.tags} columns={tagColumns}>{#snippet empty()}{t('item.noTags')}{/snippet}</SimpleTable>
    </Section>
  {/if}
</Shell>
{#if change}<ItemDialogs {change} onclose={() => (change = null)} ondone={done} />{/if}
