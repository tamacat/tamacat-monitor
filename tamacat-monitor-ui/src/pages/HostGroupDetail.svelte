<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { t, url } from '../lib/boot';
  import { flatten, hostHref, query, type MultiResult } from '../lib/zabbix';
  import { flash, flashNextPage } from '../app/flash.svelte.ts';
  import { useServers } from '../app/servers.svelte.ts';
  import Shell from '../app/Shell.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import Menu from '@tamacat/svelte-ui/Menu.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import SimpleTable from '@tamacat/svelte-ui/SimpleTable.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import { groupServers, type GroupChange, type HostGroup } from './group-api.ts';
  import type { Host } from './host-api.ts';
  import HostGroupDialogs from './HostGroupDialogs.svelte';
  import HostStatus from './HostStatus.svelte';

  let { serverId, groupId }: { serverId: number; groupId: number } = $props();

  const HOST_LIMIT = 200;
  const servers = useServers();
  const server = $derived(servers.list.find((s) => s.serverId === serverId));
  const canWrite = $derived(groupServers(servers.list).some((s) => s.serverId === serverId));
  let group = $state.raw<HostGroup | null>(null);
  let hosts = $state.raw<Host[] | null>(null);
  let error = $state('');
  let change = $state.raw<GroupChange | null>(null);

  async function load() {
    try {
      group = await api.get<HostGroup>(`/api/zabbix/servers/${serverId}/hostgroups/${groupId}`);
      document.title = `${group.name} - ${t('nav.hostgroups')}`;
      hosts = flatten(await api.get<MultiResult<Host>>('/api/zabbix/hosts' + query({ group: groupId, limit: HOST_LIMIT }, [serverId])));
    } catch (e) {
      error = errorText(e);
    }
  }
  $effect(() => void load());

  function open(kind: 'rename' | 'delete') {
    if (group) change = { kind, serverId, serverName: server?.name ?? '', group };
  }

  function done(message: string) {
    if (change?.kind === 'delete') {
      flashNextPage('success', message);
      window.location.href = url('/hostgroups');
      return;
    }
    change = null;
    flash('ok', message);
    void load();
  }

  const columns: Column<Host>[] = [
    { id: 'name', header: t('field.name'), text: (h) => h.name, cell: name, rowHeader: true },
    { id: 'status', header: t('field.status'), text: (h) => t(`host.status.${h.status}`), cell: status },
  ];
</script>

{#snippet name(h: Host)}<a href={hostHref(serverId, h.hostId)}>{h.name}</a>{/snippet}
{#snippet status(h: Host)}<HostStatus host={h} />{/snippet}

<Shell active="/hostgroups" title={group?.name ?? t(error ? 'nav.hostgroups' : 'common.loading')} path={[{ text: t('nav.hostgroups'), href: '/hostgroups' }, { text: group?.name ?? '...', href: '' }]}>
  {#snippet description()}{#if server}{server.name} (Zabbix {server.zabbixVersion}){/if}{/snippet}
  {#snippet actions()}
    {#if group && canWrite}
      <Menu align="end" items={[{ id: 'delete', text: t('action.delete') }]} onselect={() => open('delete')}>
        {#snippet trigger()}{t('table.actions')}<Icon name="down" />{/snippet}
      </Menu>
      <button type="button" class="primary" onclick={() => open('rename')}>{t('hostgroup.rename')}</button>
    {/if}
  {/snippet}
  {#if error}<Alert tone="bad">{error}</Alert>{:else if !group}<Spinner />{/if}
  {#if group}
    <Section title={t('nav.hosts')} count={group.hostCount} help={hosts && hosts.length >= HOST_LIMIT ? t('proxy.hostLimit', { limit: HOST_LIMIT }) : undefined}>
      {#if hosts}<SimpleTable rows={hosts} {columns}>{#snippet empty()}{t('host.empty')}{/snippet}</SimpleTable>{:else if !error}<Spinner />{/if}
    </Section>
  {/if}
</Shell>
{#if change}<HostGroupDialogs {change} onclose={() => (change = null)} ondone={done} />{/if}
