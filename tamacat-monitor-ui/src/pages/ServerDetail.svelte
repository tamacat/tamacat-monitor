<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { formatDateTime, t, url } from '../lib/boot';
  import type { ZabbixServer } from '../lib/types';
  import ConfirmDialog from '../app/ConfirmDialog.svelte';
  import { flash, flashNextPage } from '../app/flash.svelte.ts';
  import Shell from '../app/Shell.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Badge from '@tamacat/svelte-ui/Badge.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import Menu from '@tamacat/svelte-ui/Menu.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import { checkText, modeText, savedMessage } from './server-api.ts';
  import ServerCheck from './ServerCheck.svelte';
  import ServerForm from './ServerForm.svelte';

  let { serverId }: { serverId: number } = $props();

  let server = $state.raw<ZabbixServer | null>(null);
  let error = $state('');
  let checking = $state(false);
  let dialog = $state<'edit' | 'delete' | null>(null);

  /** Shows the server as read again, with what was done. */
  function update(s: ZabbixServer, message: string) {
    server = s;
    document.title = `${s.name} - ${t('nav.servers')}`;
    flash(s.lastStatus === 'OK' ? 'ok' : 'warn', message);
  }

  $effect(() => {
    api.get<ZabbixServer>(`/api/servers/${serverId}`).then((s) => {
      server = s;
      document.title = `${s.name} - ${t('nav.servers')}`;
    }).catch((e) => (error = errorText(e)));
  });

  async function check() {
    checking = true;
    try {
      const s = await api.post<ZabbixServer>(`/api/servers/${serverId}/check`);
      update(s, t('server.checked', { name: s.name, status: checkText(s) }));
    } catch (e) {
      flash('bad', errorText(e));
    } finally {
      checking = false;
    }
  }

  function removed(name: string) {
    flashNextPage('success', t('server.deleted', { name }));
    window.location.href = url('/servers');
  }
</script>

<Shell active="/servers" title={server?.name ?? t(error ? 'nav.servers' : 'common.loading')} path={[{ text: t('nav.servers'), href: '/servers' }, { text: server?.name ?? '...', href: '' }]}>
  {#snippet actions()}
    {#if server}
      <a class="button" href={url(`/server?id=${serverId}`)}>{t('server.dashboard')}</a>
      <button type="button" disabled={checking} onclick={() => void check()}>{#if checking}<Spinner />{:else}<Icon name="refresh" />{/if}{t('server.check')}</button>
      <Menu align="end" items={[{ id: 'delete', text: t('action.delete') }]} onselect={() => (dialog = 'delete')}>
        {#snippet trigger()}{t('table.actions')}<Icon name="down" />{/snippet}
      </Menu>
      <button type="button" class="primary" onclick={() => (dialog = 'edit')}>{t('action.edit')}</button>
    {/if}
  {/snippet}
  {#if error}<Alert tone="bad">{error}</Alert>{:else if !server}<Spinner />{/if}
  {#if server}
    <Section title={t('detail.overview')}>
      <dl class="facts">
        <div><dt>{t('field.zabbixVersion')}</dt><dd>{server.zabbixVersion ?? '-'}</dd></div>
        <div><dt>{t('field.status')}</dt><dd><ServerCheck {server} /></dd></div>
        <div><dt>{t('field.lastChecked')}</dt><dd>{formatDateTime(server.lastCheckedAt)}</dd></div>
        <div><dt>{t('field.mode')}</dt><dd><Badge tone={server.writable ? 'ok' : 'muted'}>{modeText(server)}</Badge></dd></div>
        <div><dt>{t('field.dbUrl')}</dt><dd><code>{server.dbUrl}</code></dd></div>
        <div><dt>{t('server.readAccount')}</dt><dd>{server.readUser}</dd></div>
        <div><dt>{t('server.writeAccount')}</dt><dd>{server.writeUser ?? '-'}</dd></div>
        <div><dt>{t('field.description')}</dt><dd>{server.description || '-'}</dd></div>
      </dl>
    </Section>
  {/if}
</Shell>
{#if server && dialog === 'edit'}
  <ServerForm {server} onclose={() => (dialog = null)} onsaved={(s) => { dialog = null; update(s, savedMessage(s)); }} />
{:else if server && dialog === 'delete'}
  {@const { name } = server}
  <ConfirmDialog title={t('server.deleteTitle')} text={t('server.deleteConfirm', { name })} confirmLabel={t('action.delete')} onclose={() => (dialog = null)}
    run={() => api.del(`/api/servers/${serverId}`)} ondone={() => removed(name)} />
{/if}
