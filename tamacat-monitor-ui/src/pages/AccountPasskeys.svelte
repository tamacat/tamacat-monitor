<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { formatDateTime, t } from '../lib/boot';
  import { passkeysSupported } from '../lib/webauthn';
  import { flash } from '../app/flash.svelte.ts';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import SimpleTable from '@tamacat/svelte-ui/SimpleTable.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import type { Column } from '@tamacat/svelte-ui/table';
  import PasskeyDialog, { type Passkey, type PasskeyAction } from './PasskeyDialog.svelte';

  /**
   * Passkeys of the own account (T-801): add (password, then the browser / device dialog), rename, delete
   * (password). A passkey signs in alone, and is also accepted as the second step after the password.
   */
  let data = $state.raw<{ enabled: boolean; passkeys: Passkey[] } | null>(null);
  let error = $state('');
  let dialog = $state.raw<PasskeyAction | null>(null);

  async function load() {
    error = '';
    try {
      data = await api.get('/api/me/passkeys');
    } catch (e) {
      error = errorText(e);
    }
  }
  void load();

  const columns: Column<Passkey>[] = [
    { id: 'name', header: t('field.name'), text: (p) => p.name, rowHeader: true },
    { id: 'synced', header: t('passkey.synced'), text: (p) => t(p.synced ? 'common.yes' : 'common.no') },
    { id: 'created', header: t('passkey.created'), text: (p) => formatDateTime(p.createdAt) },
    { id: 'used', header: t('passkey.lastUsed'), text: (p) => (p.lastUsedAt ? formatDateTime(p.lastUsedAt) : t('passkey.never')) },
    { id: 'ops', header: t('table.actions'), text: () => '', cell: ops },
  ];
</script>

{#snippet ops(p: Passkey)}
  <span class="row">
    <button type="button" aria-label="{t('passkey.rename')}: {p.name}" onclick={() => (dialog = { kind: 'rename', passkey: p })}>{t('passkey.rename')}</button>
    <button type="button" aria-label="{t('action.delete')}: {p.name}" onclick={() => (dialog = { kind: 'delete', passkey: p })}>{t('action.delete')}</button>
  </span>
{/snippet}

<!-- hidden when not configured on this server (webauthn.rp-id) -->
{#if data?.enabled !== false}
  <Section title={t('passkey.title')} count={data?.passkeys.length} help={t('passkey.help')}>
    {#snippet actions()}
      <button type="button" disabled={!data || !passkeysSupported()} onclick={() => (dialog = { kind: 'add', name: t('passkey.defaultName', { n: (data?.passkeys.length ?? 0) + 1 }) })}>{t('passkey.add')}</button>
    {/snippet}
    {#if error}<Alert tone="bad">{error}</Alert>{/if}
    {#if data}
      <SimpleTable rows={data.passkeys} {columns}>{#snippet empty()}{t(passkeysSupported() ? 'passkey.empty' : 'error.passkey.unsupported')}{/snippet}</SimpleTable>
    {:else if !error}<Spinner />{/if}
  </Section>
{/if}
{#if dialog}
  <PasskeyDialog action={dialog} onclose={() => (dialog = null)} ondone={(message) => { dialog = null; flash('ok', message); void load(); }} />
{/if}
