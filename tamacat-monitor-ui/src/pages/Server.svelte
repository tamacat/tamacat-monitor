<script lang="ts">
  import { formatDateTime, t, url } from '../lib/boot';
  import { duration, label } from '../lib/zabbix';
  import { Polled } from '../app/polled.svelte.ts';
  import ReloadButton from '../app/ReloadButton.svelte';
  import Severity from '../app/Severity.svelte';
  import Shell from '../app/Shell.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import SimpleTable from '@tamacat/svelte-ui/SimpleTable.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import type { Problem, ServerCard } from './dashboard-api.ts';
  import Figures from './Figures.svelte';
  import ServerState from './ServerState.svelte';

  interface Unavailable {
    hostId: number;
    name: string;
    interfaceType: number;
    error: string;
  }

  const id = Number(new URLSearchParams(window.location.search).get('id'));
  const detail = new Polled<{ card: ServerCard; problems: Problem[]; unavailableHosts: Unavailable[] }>(`/api/dashboard/servers/${id}`);
  const c = $derived(detail.data?.card);

  const problemColumns: Column<Problem>[] = [
    { id: 'severity', header: t('field.severity'), text: (p) => String(p.severity), cell: severity, width: 130 },
    { id: 'name', header: t('field.problem'), text: (p) => p.name, rowHeader: true },
    { id: 'hosts', header: t('field.host'), text: (p) => p.hosts.join(', ') },
    { id: 'since', header: t('field.since'), text: (p) => formatDateTime(p.clock), width: 150 },
    { id: 'duration', header: t('field.duration'), text: (p) => duration(p.clock) },
    { id: 'ack', header: t('field.acknowledged'), text: (p) => t(p.acknowledged ? 'common.yes' : 'common.no') },
  ];
  const hostColumns: Column<Unavailable>[] = [
    { id: 'name', header: t('field.host'), text: (h) => h.name, rowHeader: true },
    { id: 'type', header: t('field.type'), text: (h) => label('interface', h.interfaceType) },
    { id: 'error', header: t('dashboard.error'), text: (h) => h.error },
  ];
</script>

{#snippet severity(p: Problem)}<Severity value={p.severity} />{/snippet}

<Shell active="/" title={c?.name ?? t(detail.error ? 'dashboard.serverTitle' : 'common.loading')} path={[{ text: c?.name ?? '...', href: '' }]}>
  {#snippet description()}{#if c}Zabbix {c.zabbixVersion ?? '-'}{#if c.collectedAt}{' / '}{t('dashboard.updated', { time: formatDateTime(c.collectedAt) })}{/if}{/if}{/snippet}
  {#snippet actions()}<ReloadButton loading={detail.loading} onclick={() => void detail.load()} />{/snippet}
  {#if detail.error}<Alert tone="bad">{detail.error}</Alert>{:else if !detail.data}<Spinner />{/if}
  {#if detail.data && c}
    <Section title={t('dashboard.summary')}>
      {#snippet actions()}<ServerState {c} />{/snippet}
      {#if c.summary}
        <Figures s={c.summary} />
        <dl class="facts">
          <div><dt>{t('dashboard.hostsDisabled')}</dt><dd>{c.summary.hostsDisabled}</dd></div>
          <div><dt>{t('dashboard.hostsInMaintenance')}</dt><dd>{c.summary.hostsInMaintenance}</dd></div>
          <div><dt>{t('dashboard.itemsEnabled')}</dt><dd>{c.summary.itemsEnabled}</dd></div>
        </dl>
      {:else}<span class="muted">{t('dashboard.noData')}</span>{/if}
    </Section>
    <Section title={t('dashboard.topProblems')} count={detail.data.problems.length} help={t('dashboard.topProblemsHelp')}>
      {#snippet actions()}<a href={url('/problems')}>{t('dashboard.allProblems')}</a>{/snippet}
      <SimpleTable rows={detail.data.problems} columns={problemColumns}>{#snippet empty()}<Status tone="ok">{t('dashboard.noProblem')}</Status>{/snippet}</SimpleTable>
    </Section>
    <Section title={t('dashboard.unavailableHosts')} count={detail.data.unavailableHosts.length}>
      <SimpleTable rows={detail.data.unavailableHosts} columns={hostColumns}>{#snippet empty()}<Status tone="ok">{t('dashboard.allAvailable')}</Status>{/snippet}</SimpleTable>
    </Section>
  {/if}
</Shell>
