<script lang="ts">
  import { api } from '../lib/api';
  import { t, url } from '../lib/boot';
  import { flash } from '../app/flash.svelte.ts';
  import { formErrors } from '../app/form-errors.ts';
  import FormAlert from '../app/FormAlert.svelte';
  import NewPassword from '../app/NewPassword.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';

  /** Changes the own password; {@code forced}: required before anything else. */
  let { forced }: { forced: boolean } = $props();

  let current = $state('');
  let secret = $state({ password: '', confirm: '' });
  let mismatch = $state(false);
  let busy = $state(false);
  let error = $state.raw<unknown>(null);
  const errors = $derived(formErrors(error, ['currentPassword', 'newPassword']));

  async function save(e: SubmitEvent) {
    e.preventDefault();
    error = null;
    mismatch = secret.password !== secret.confirm;
    if (mismatch || busy) return;
    busy = true;
    try {
      await api.post('/api/me/password', { currentPassword: current, newPassword: secret.password });
      if (forced) {
        window.location.href = url('/');
        return;
      }
      current = '';
      secret = { password: '', confirm: '' };
      flash('ok', t('account.passwordChanged'));
    } catch (x) {
      error = x;
    }
    busy = false;
  }
</script>

<Section title={t('account.changePassword')}>
  <form class="stack narrow" onsubmit={save} novalidate>
    <FormAlert text={errors.general} />
    <Field label={t('field.currentPassword')} error={errors.fields.currentPassword}><input type="password" bind:value={current} autocomplete="current-password" /></Field>
    <NewPassword label={t('field.newPassword')} bind:value={secret} error={errors.fields.newPassword} {mismatch} />
    <div><button type="submit" class="primary" disabled={busy || !current || !secret.password || !secret.confirm}>{t('account.changePassword')}</button></div>
  </form>
</Section>
