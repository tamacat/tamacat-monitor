<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { t, url } from '../lib/boot';
  import { label, resolveHostGroups } from '../lib/zabbix';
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
  import Availability from './Availability.svelte';
  import type { Host, HostChange, HostDetail } from './host-api.ts';
  import HostDialogs from './HostDialogs.svelte';
  import HostStatus from './HostStatus.svelte';

  let { serverId, hostId }: { serverId: number; hostId: number } = $props();

  const servers = useServers();
  const server = $derived(servers.list.find((s) => s.serverId === serverId));
  const canWrite = $derived(writableServers(servers.list).some((s) => s.serverId === serverId));
  let detail = $state.raw<HostDetail | null>(null);
  let error = $state('');
  let change = $state.raw<HostChange | null>(null);
  const h = $derived(detail?.host);
  const of = (path: string) => url(`${path}?server=${serverId}&host=${hostId}`);

  async function load() {
    try {
      detail = await api.get<HostDetail>(`/api/zabbix/servers/${serverId}/hosts/${hostId}`);
      document.title = `${detail.host.name} - ${t('nav.hosts')}`;
    } catch (e) {
      error = errorText(e);
    }
  }
  $effect(() => void load());

  async function edit(d: HostDetail) {
    const ids = d.host.groupIds.map(String);
    const names = new Map((await resolveHostGroups(serverId)(ids)).map((g) => [g.value, g.label]));
    // a group whose name cannot be read must stay in the list, or saving would take the host out of it
    change = { kind: 'edit', serverId, detail: d, groups: ids.map((value) => ({ value, label: names.get(value) ?? value })) };
  }

  function done(message: string) {
    if (change?.kind === 'delete') {
      flashNextPage('success', message);
      window.location.href = url('/hosts');
      return;
    }
    change = null;
    flash('ok', message);
    void load();
  }

  const interfaceColumns: Column<Host['interfaces'][number]>[] = [
    { id: 'type', header: t('field.type'), text: (i) => label('interface', i.type) + (i.main ? ' *' : '') },
    { id: 'address', header: t('field.address'), text: (i) => `${i.address}:${i.port}` },
    { id: 'availability', header: t('field.availability'), text: (i) => label('available', i.available), cell: availability },
    { id: 'error', header: t('dashboard.error'), text: (i) => i.error || '-' },
  ];
  const tagColumns: Column<HostDetail['tags'][number]>[] = [
    { id: 'tag', header: t('field.tag'), text: (x) => x.tag },
    { id: 'value', header: t('field.value'), text: (x) => x.value },
  ];
</script>

{#snippet availability(i: Host['interfaces'][number])}<Availability value={i.available} />{/snippet}

<Shell active="/hosts" title={h?.name ?? t('common.loading')} path={[{ text: t('nav.hosts'), href: '/hosts' }, { text: h?.name ?? '...', href: '' }]}>
  {#snippet description()}{#if server}{server.name} (Zabbix {server.zabbixVersion}){/if}{/snippet}
  {#snippet actions()}
    <a class="button" href={of('/latest')}>{t('host.showLatest')}</a>
    <a class="button" href={of('/items')}>{t('host.showItems')}</a>
    {#if canWrite && detail && h}
      {@const d = detail}
      <Menu align="end" items={[{ id: 'templates', text: t('template.button') }, { id: 'delete', text: t('action.delete') }]}
        onselect={(id) => (change = id === 'templates' ? { kind: 'templates', serverId, host: d.host } : { kind: 'delete', serverId, serverName: server?.name ?? '', host: d.host })}>
        {#snippet trigger()}{t('table.actions')}<Icon name="down" />{/snippet}
      </Menu>
      <button type="button" class="primary" onclick={() => void edit(d)}>{t('action.edit')}</button>
    {/if}
  {/snippet}
  {#if error}<Alert tone="bad">{error}</Alert>{:else if !detail}<Spinner />{/if}
  {#if detail && h}
    <Section title={t('detail.overview')}>
      <dl class="facts">
        <div><dt>{t('field.hostName')}</dt><dd>{h.host}</dd></div>
        <div><dt>{t('field.status')}</dt><dd><HostStatus host={h} /></dd></div>
        <div><dt>{t('field.proxy')}</dt><dd>{h.proxy ?? '-'}</dd></div>
        <div><dt>{t('field.hostGroups')}</dt><dd>{h.groups.join(', ') || '-'}</dd></div>
        <div><dt>{t('field.templates')}</dt><dd>{detail.templates.join(', ') || '-'}</dd></div>
        <div><dt>{t('field.items')}</dt><dd><a href={of('/items')}>{detail.itemCount}</a></dd></div>
        <div><dt>{t('field.triggers')}</dt><dd>{detail.triggerCount}</dd></div>
        <div><dt>{t('nav.problems')}</dt><dd>{detail.problemCount}</dd></div>
        <div><dt>{t('field.description')}</dt><dd>{detail.description || '-'}</dd></div>
      </dl>
    </Section>
    <Section title={t('field.interfaces')} count={h.interfaces.length}>
      <SimpleTable rows={h.interfaces} columns={interfaceColumns}>{#snippet empty()}-{/snippet}</SimpleTable>
    </Section>
    <Section title={t('field.tags')} count={detail.tags.length}>
      <SimpleTable rows={detail.tags} columns={tagColumns}>{#snippet empty()}{t('host.noTags')}{/snippet}</SimpleTable>
    </Section>
  {/if}
</Shell>
{#if change}<HostDialogs {change} onclose={() => (change = null)} ondone={done} />{/if}
