<script lang="ts">
  import qrcode from 'qrcode-generator';
  import { api } from '../lib/api';
  import { t } from '../lib/boot';
  import { flash } from '../app/flash.svelte.ts';
  import { formErrors } from '../app/form-errors.ts';
  import FormAlert from '../app/FormAlert.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import Status from '@tamacat/svelte-ui/Status.svelte';

  /**
   * Two-factor authentication of the own account (T-602): set up with an authenticator app (QR code or
   * key), confirm with a code and the password, keep the recovery codes; disable with password and a code.
   */
  let status = $state.raw<{ enabled: boolean; recoveryCodesLeft: number } | null>(null);
  let setup = $state.raw<{ secret: string; uri: string } | null>(null);
  let codes = $state.raw<string[]>([]);
  let password = $state('');
  let code = $state('');
  let busy = $state(false);
  let error = $state.raw<unknown>(null);
  const errors = $derived(formErrors(error, ['password', 'code']));

  async function run(f: () => Promise<void>) {
    if (busy) return;
    busy = true;
    error = null;
    try {
      await f();
    } catch (e) {
      error = e;
    }
    busy = false;
    password = '';
    code = '';
  }

  const load = async () => {
    status = await api.get('/api/me/mfa');
  };
  void run(load);

  const start = () => run(async () => {
    codes = [];
    setup = await api.post('/api/me/mfa/setup');
  });
  const enable = () => run(async () => {
    codes = (await api.post<{ recoveryCodes: string[] }>('/api/me/mfa/enable', { password, code })).recoveryCodes;
    setup = null;
    flash('ok', t('mfa.enabled'));
    await load();
  });
  const disable = () => run(async () => {
    await api.post('/api/me/mfa/disable', { password, code });
    codes = [];
    flash('ok', t('mfa.disabled'));
    await load();
  });

  function cancel() {
    setup = null;
    error = null;
    password = '';
    code = '';
  }

  /** QR code as an image in a data URL (allowed by the CSP: img-src 'self' data:). */
  function qr(text: string): string {
    const q = qrcode(0, 'M');
    q.addData(text);
    q.make();
    return q.createDataURL(4, 8);
  }
</script>

{#snippet confirm(label: string, save: () => Promise<void>)}
  <form class="stack narrow" onsubmit={(e) => { e.preventDefault(); if (password && code) void save(); }} novalidate>
    <div class="grid-2">
      <Field label={t('field.currentPassword')} error={errors.fields.password}><input type="password" bind:value={password} autocomplete="current-password" /></Field>
      <Field label={t('mfa.code')} error={errors.fields.code}><input type="text" bind:value={code} autocomplete="one-time-code" spellcheck="false" /></Field>
    </div>
    <div class="row">
      <button type="submit" class={setup ? 'primary' : ''} disabled={busy || !password || !code}>{label}</button>
      {#if setup}<button type="button" class="ghost" disabled={busy} onclick={cancel}>{t('action.cancel')}</button>{/if}
    </div>
  </form>
{/snippet}

<Section title={t('mfa.title')} help={t('mfa.help')}>
  <FormAlert text={errors.general} />
  {#if status}
    <div><Status tone={status.enabled ? 'ok' : 'off'}>{status.enabled ? t('mfa.on', { n: status.recoveryCodesLeft }) : t('mfa.off')}</Status></div>
  {/if}
  {#if codes.length > 0}
    <Alert tone="warn">
      <b>{t('mfa.recoveryTitle')}</b> {t('mfa.recoveryHelp')}
      <ul>{#each codes as c (c)}<li><code>{c}</code></li>{/each}</ul>
    </Alert>
  {/if}
  {#if setup}
    <div class="row setup">
      <img src={qr(setup.uri)} alt={t('mfa.qr')} width="200" height="200" />
      <div class="stack">
        <span>{t('mfa.scan')}</span>
        <span class="muted small">{t('mfa.key')}</span>
        <code>{setup.secret.replace(/(.{4})/g, '$1 ').trim()}</code>
      </div>
    </div>
    {@render confirm(t('mfa.enable'), enable)}
  {:else if status?.enabled}
    <span class="muted small">{t('mfa.disableHelp')}</span>
    {@render confirm(t('mfa.disable'), disable)}
  {:else if status}
    <div><button type="button" disabled={busy} onclick={() => void start()}>{t('mfa.setup')}</button></div>
  {/if}
</Section>

<style>
  .setup {
    align-items: flex-start;
    gap: 16px;
  }
  .setup .stack {
    flex: 1 1 240px;
  }
  code {
    overflow-wrap: anywhere;
  }
  ul {
    display: flex;
    flex-wrap: wrap;
    gap: 4px 20px;
    margin: 8px 0 0;
    padding: 0;
    list-style: none;
  }
</style>
