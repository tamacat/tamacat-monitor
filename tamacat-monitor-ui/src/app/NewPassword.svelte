<script lang="ts" module>
  /** A new password typed twice. */
  export interface PasswordInput {
    password: string;
    confirm: string;
  }
</script>

<script lang="ts">
  import { t } from '../lib/boot';
  import Field from '@tamacat/svelte-ui/Field.svelte';

  let { value = $bindable(), label, error, mismatch }: {
    value: PasswordInput;
    label: string;
    error?: string;
    /** saving was tried with two different passwords */
    mismatch: boolean;
  } = $props();
</script>

<div class="grid-2">
  <Field {label} help={t('account.passwordRule')} {error}><input type="password" bind:value={value.password} autocomplete="new-password" /></Field>
  <Field label={t('field.confirmPassword')} error={mismatch && value.password !== value.confirm ? t('error.password.mismatch') : undefined}>
    <input type="password" bind:value={value.confirm} autocomplete="new-password" />
  </Field>
</div>
