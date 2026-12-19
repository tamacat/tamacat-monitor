<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { t, url } from '../lib/boot';
  import { label } from '../lib/zabbix';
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
  import { conditionValue, TRIGGER, type ActionChange, type ActionDetail, type ActionInput } from './action-api.ts';
  import ActionDialogs from './ActionDialogs.svelte';
  import ActionStatus from './ActionStatus.svelte';

  let { serverId, actionId }: { serverId: number; actionId: number } = $props();

  const servers = useServers();
  const server = $derived(servers.list.find((s) => s.serverId === serverId && s.admin));
  let detail = $state.raw<ActionDetail | null>(null);
  let error = $state('');
  let opening = $state(false);
  let change = $state.raw<ActionChange | null>(null);
  const a = $derived(detail?.action);

  async function load() {
    try {
      detail = await api.get<ActionDetail>(`/api/zabbix/servers/${serverId}/actions/${actionId}`);
      document.title = `${detail.action.name} - ${t('nav.actions')}`;
    } catch (e) {
      error = errorText(e);
    }
  }
  $effect(() => void load());

  /** Opens the form, or tells why the action cannot be edited here. */
  async function edit() {
    opening = true;
    try {
      const r = await api.get<{ input: ActionInput; reason: string | null }>(`/api/zabbix/servers/${serverId}/actions/${actionId}/edit`);
      if (r.reason) flash('info', t(r.reason));
      else change = { kind: 'edit', actionId, input: r.input };
    } catch (e) {
      flash('bad', errorText(e));
    } finally {
      opening = false;
    }
  }

  function done(message: string) {
    if (change?.kind === 'delete') {
      flashNextPage('success', message);
      window.location.href = url(`/actions?server=${serverId}`);
      return;
    }
    change = null;
    flash('ok', message);
    void load();
  }

  const conditions: Column<ActionDetail['conditions'][number]>[] = [
    { id: 'type', header: t('field.type'), text: (c) => label('conditionType', c.conditionType) },
    { id: 'op', header: t('field.operator'), text: (c) => label('operator', c.operator) },
    { id: 'value', header: t('field.value'), text: conditionValue },
  ];
  const operations: Column<ActionDetail['operations'][number]>[] = [
    { id: 'phase', header: t('field.phase'), text: (o) => label('recovery', o.recovery) },
    { id: 'type', header: t('field.type'), text: (o) => label('operationType', o.operationType), width: 140 },
    { id: 'steps', header: t('field.steps'), text: (o) => (o.recovery === 0 ? `${o.stepFrom} - ${o.stepTo === 0 ? '∞' : o.stepTo}` : '') },
    { id: 'to', header: t('field.recipient'), text: (o) => [...o.userGroups, ...o.users].join(', ') || '-', width: 160 },
    { id: 'media', header: t('field.mediaType'), text: (o) => o.mediaType ?? t('action.allMedia'), width: 140 },
  ];
</script>

<Shell active="/actions" title={a?.name ?? t(error ? 'nav.actions' : 'common.loading')} path={[{ text: t('nav.actions'), href: `/actions?server=${serverId}` }, { text: a?.name ?? '...', href: '' }]}>
  {#snippet description()}{#if server}{server.name} (Zabbix {server.zabbixVersion}){/if}{/snippet}
  {#snippet actions()}
    {#if a && server?.writable && a.eventSource === TRIGGER}
      <Menu align="end" items={[{ id: 'delete', text: t('action.delete') }]} onselect={() => (change = { kind: 'delete', action: a })}>
        {#snippet trigger()}{t('table.actions')}<Icon name="down" />{/snippet}
      </Menu>
      <button type="button" class="primary" disabled={opening} onclick={() => void edit()}>{t('action.edit')}</button>
    {/if}
  {/snippet}
  {#if error}<Alert tone="bad">{error}</Alert>{:else if !detail}<Spinner />{/if}
  {#if detail && a}
    <Section title={t('detail.overview')}>
      <dl class="facts">
        <div><dt>{t('field.eventSource')}</dt><dd>{label('eventSource', a.eventSource)}</dd></div>
        <div><dt>{t('field.status')}</dt><dd><ActionStatus action={a} /></dd></div>
        <div><dt>{t('field.calculation')}</dt><dd>{detail.evalType === 3 ? detail.formula : label('evalType', detail.evalType)}</dd></div>
        <div><dt>{t('field.escPeriod')}</dt><dd>{a.escPeriod}</dd></div>
      </dl>
    </Section>
    <Section title={t('action.conditions')} count={detail.conditions.length}>
      <SimpleTable rows={detail.conditions} columns={conditions}>{#snippet empty()}-{/snippet}</SimpleTable>
    </Section>
    <Section title={t('action.operations')} count={detail.operations.length}>
      <SimpleTable rows={detail.operations} columns={operations}>{#snippet empty()}-{/snippet}</SimpleTable>
    </Section>
  {/if}
</Shell>
{#if change && server}<ActionDialogs {server} {change} onclose={() => (change = null)} ondone={done} />{/if}
