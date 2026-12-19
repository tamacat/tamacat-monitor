<script lang="ts">
  import { untrack } from 'svelte';
  import { api } from '../lib/api';
  import { boot, ROLES, t, type Role } from '../lib/boot';
  import type { User } from '../lib/types';
  import { formErrors } from '../app/form-errors.ts';
  import FormAlert from '../app/FormAlert.svelte';
  import NewPassword from '../app/NewPassword.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Modal from '@tamacat/svelte-ui/Modal.svelte';
  import { LOCALES } from './user-api.ts';

  /** Creates a user, or changes {@code user}. */
  let { user, onclose, onsaved }: { user?: User; onclose: () => void; onsaved: (u: User) => void } = $props();

  const FIELDS = ['loginId', 'displayName', 'email', 'locale', 'roles', 'password'] as const;
  let f = $state(untrack(() => ({
    loginId: user?.loginId ?? '',
    displayName: user?.displayName ?? '',
    email: user?.email ?? '',
    locale: user?.locale ?? boot.locale,
    enabled: user?.enabled ?? true,
    roles: user?.roles ?? (['VIEWER'] as Role[]),
  })));
  let secret = $state({ password: '', confirm: '' });
  let mismatch = $state(false);
  let error = $state.raw<unknown>(null);
  const errors = $derived(formErrors(error, FIELDS));

  async function save() {
    error = null;
    mismatch = !user && secret.password !== secret.confirm;
    if (mismatch) return;
    const body = { ...f, email: f.email || null };
    try {
      onsaved(user ? await api.put<User>(`/api/users/${user.userId}`, body) : await api.post<User>('/api/users', { ...body, password: secret.password }));
    } catch (e) {
      error = e;
    }
  }
</script>

<Modal title={t(user ? 'user.edit' : 'user.create')} {onclose} onconfirm={save}>
  <FormAlert text={errors.general} />
  <Field label={t('field.loginId')} help={user ? undefined : t('user.loginIdRule')} error={errors.fields.loginId}>
    <input type="text" bind:value={f.loginId} disabled={user !== undefined} autocomplete="off" spellcheck="false" />
  </Field>
  <Field label={t('field.displayName')} error={errors.fields.displayName}><input type="text" bind:value={f.displayName} autocomplete="off" /></Field>
  <Field label={t('field.email')} error={errors.fields.email}><input type="email" bind:value={f.email} autocomplete="off" /></Field>
  <Field label={t('field.locale')} error={errors.fields.locale}>
    <select bind:value={f.locale}>{#each Object.entries(LOCALES) as [value, label] (value)}<option {value}>{label}</option>{/each}</select>
  </Field>
  <label class="check"><input type="checkbox" bind:checked={f.enabled} />{t('field.enabled')}</label>
  <Field group label={t('field.roles')} error={errors.fields.roles}>
    {#each ROLES as r (r)}
      <label class="check"><input type="checkbox" value={r} bind:group={f.roles} /><span>{t(`role.${r}`)} <span class="muted small">{t(`role.${r}.help`)}</span></span></label>
    {/each}
  </Field>
  {#if !user}<NewPassword label={t('field.initialPassword')} bind:value={secret} error={errors.fields.password} {mismatch} />{/if}
</Modal>
