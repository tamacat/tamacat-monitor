<script lang="ts" module>
  export interface Passkey {
    passkeyId: number;
    name: string;
    synced: boolean;
    createdAt: string;
    lastUsedAt?: string;
  }

  export type PasskeyAction = { kind: 'add'; name: string } | { kind: 'rename' | 'delete'; passkey: Passkey };
</script>

<script lang="ts">
  import { untrack } from 'svelte';
  import { api } from '../lib/api';
  import { t } from '../lib/boot';
  import { createPasskey } from '../lib/webauthn';
  import { formErrors } from '../app/form-errors.ts';
  import FormAlert from '../app/FormAlert.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Modal from '@tamacat/svelte-ui/Modal.svelte';

  /** Adds, renames or deletes a passkey; adding and deleting ask for the password. */
  let { action, onclose, ondone }: { action: PasskeyAction; onclose: () => void; ondone: (message: string) => void } = $props();

  const TEXTS = { add: ['passkey.add', 'passkey.create'], rename: ['passkey.rename', 'action.save'], delete: ['passkey.deleteTitle', 'action.delete'] };
  let name = $state(untrack(() => (action.kind === 'add' ? action.name : action.passkey.name)));
  let password = $state('');
  let error = $state.raw<unknown>(null);
  const errors = $derived(formErrors(error, ['name', 'password']));

  async function run(): Promise<string> {
    if (action.kind === 'add') {
      const credential = await createPasskey(await api.post('/api/me/passkeys/options', { password }));
      await api.post('/api/me/passkeys', { name, credential });
      return t('passkey.added', { name });
    }
    const path = `/api/me/passkeys/${action.passkey.passkeyId}`;
    if (action.kind === 'rename') {
      await api.put(path, { name });
      return t('passkey.renamed', { name });
    }
    await api.post(`${path}/delete`, { password });
    return t('passkey.deleted', { name });
  }

  async function save() {
    error = null;
    let message: string;
    try {
      message = await run();
    } catch (e) {
      error = e;
      password = '';
      return;
    }
    ondone(message);
  }
</script>

<Modal title={t(TEXTS[action.kind][0])} confirmLabel={t(TEXTS[action.kind][1])} danger={action.kind === 'delete'} {onclose} onconfirm={save}>
  <FormAlert text={errors.general} />
  {#if action.kind === 'delete'}<span>{t('passkey.deleteConfirm', { name })}</span>{:else}
    <Field label={t('field.name')} help={t('passkey.nameHelp')} error={errors.fields.name}><input type="text" bind:value={name} autocomplete="off" /></Field>
  {/if}
  {#if action.kind !== 'rename'}
    <Field label={t('field.currentPassword')} error={errors.fields.password}><input type="password" bind:value={password} autocomplete="current-password" /></Field>
  {/if}
  {#if action.kind === 'add'}<span class="muted small">{t('passkey.addHelp')}</span>{/if}
</Modal>
