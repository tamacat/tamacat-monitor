<script lang="ts">
  import { api } from '../lib/api';
  import { t } from '../lib/boot';
  import type { User } from '../lib/types';
  import { formErrors } from '../app/form-errors.ts';
  import FormAlert from '../app/FormAlert.svelte';
  import NewPassword from '../app/NewPassword.svelte';
  import Modal from '@tamacat/svelte-ui/Modal.svelte';

  /** Sets a password for a user, who must change it at the next sign-in. */
  let { user, onclose, ondone }: { user: User; onclose: () => void; ondone: () => void } = $props();

  let secret = $state({ password: '', confirm: '' });
  let mismatch = $state(false);
  let error = $state.raw<unknown>(null);
  const errors = $derived(formErrors(error, ['password']));

  async function save() {
    error = null;
    mismatch = secret.password !== secret.confirm;
    if (mismatch) return;
    try {
      await api.post(`/api/users/${user.userId}/password`, { password: secret.password });
    } catch (e) {
      error = e;
      return;
    }
    ondone();
  }
</script>

<Modal title={t('user.resetPassword')} {onclose} onconfirm={save}>
  <span>{t('user.resetPasswordHelp', { name: user.loginId })}</span>
  <FormAlert text={errors.general} />
  <NewPassword label={t('field.newPassword')} bind:value={secret} error={errors.fields.password} {mismatch} />
</Modal>
