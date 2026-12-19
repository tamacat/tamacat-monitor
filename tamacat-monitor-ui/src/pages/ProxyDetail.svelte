<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { formatDateTime, t } from '../lib/boot';
  import { hostHref } from '../lib/zabbix';
  import { useServers } from '../app/servers.svelte.ts';
  import Shell from '../app/Shell.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import SimpleTable from '@tamacat/svelte-ui/SimpleTable.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import { lastSeen, type Proxy } from './proxy-api.ts';
  import ProxyState from './ProxyState.svelte';
  import ProxyVersion from './ProxyVersion.svelte';

  interface ProxyHost {
    hostId: number;
    host: string;
    name: string;
    status: number;
    viaGroup: boolean;
  }

  let { serverId, proxyId }: { serverId: number; proxyId: number } = $props();

  const servers = useServers();
  const server = $derived(servers.list.find((s) => s.serverId === serverId));
  let d = $state.raw<{ proxy: Proxy; hosts: ProxyHost[]; hostLimit: number } | null>(null);
  let error = $state('');
  const p = $derived(d?.proxy);

  $effect(() => {
    api.get<{ proxy: Proxy; hosts: ProxyHost[]; hostLimit: number }>(`/api/zabbix/servers/${serverId}/proxies/${proxyId}`)
      .then((r) => {
        d = r;
        document.title = `${r.proxy.name} - ${t('nav.proxies')}`;
      })
      .catch((e) => (error = errorText(e)));
  });

  const columns: Column<ProxyHost>[] = [
    { id: 'name', header: t('field.name'), text: (h) => h.name, cell: name, rowHeader: true },
    { id: 'host', header: t('field.hostName'), text: (h) => h.host },
    { id: 'status', header: t('field.status'), text: (h) => t(`host.status.${h.status}`), cell: status },
    { id: 'assignment', header: t('field.assignment'), text: (h) => t(h.viaGroup ? 'proxy.viaGroup' : 'proxy.direct') },
  ];
</script>

{#snippet name(h: ProxyHost)}<a href={hostHref(serverId, h.hostId)}>{h.name}</a>{/snippet}
{#snippet status(h: ProxyHost)}<Status tone={h.status === 0 ? 'ok' : 'off'}>{t(`host.status.${h.status}`)}</Status>{/snippet}

<Shell active="/proxies" title={p?.name ?? t(error ? 'nav.proxies' : 'common.loading')} path={[{ text: t('nav.proxies'), href: '/proxies' }, { text: p?.name ?? '...', href: '' }]}>
  {#snippet description()}{#if server}{server.name} (Zabbix {server.zabbixVersion}){/if}{/snippet}
  {#if error}<Alert tone="bad">{error}</Alert>{:else if !d}<Spinner />{/if}
  {#if d && p}
    <Section title={t('detail.overview')}>
      <dl class="facts">
        <div><dt>{t('field.state')}</dt><dd><ProxyState value={p.state} zabbixVersion={server?.zabbixVersion} /></dd></div>
        <div><dt>{t('proxy.lastSeen')}</dt><dd>{lastSeen(p)}{p.lastAccess ? ` (${formatDateTime(p.lastAccess)})` : ''}</dd></div>
        <div><dt>{t('field.mode')}</dt><dd>{t(`proxy.mode.${p.mode}`)}</dd></div>
        <div><dt>{t('field.address')}</dt><dd>{p.address || '-'}</dd></div>
        <div><dt>{t('field.version')}</dt><dd><ProxyVersion {p} /></dd></div>
        <div><dt>{t('proxy.group')}</dt><dd>{p.proxyGroup ?? '-'}</dd></div>
        <div><dt>{t('proxy.hosts')}</dt><dd>{p.hostCount}</dd></div>
        <div><dt>{t('proxy.items')}</dt><dd>{p.itemCount}</dd></div>
        <div><dt>{t('field.description')}</dt><dd>{p.description || '-'}</dd></div>
      </dl>
    </Section>
    <Section title={t('proxy.monitoredHosts')} count={p.hostCount} help={d.hosts.length >= d.hostLimit ? t('proxy.hostLimit', { limit: d.hostLimit }) : undefined}>
      <SimpleTable rows={d.hosts} {columns}>{#snippet empty()}{t('proxy.noHosts')}{/snippet}</SimpleTable>
    </Section>
  {/if}
</Shell>
