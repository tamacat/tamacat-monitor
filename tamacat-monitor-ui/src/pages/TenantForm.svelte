<script lang="ts">
  import { untrack } from 'svelte';
  import { api } from '../lib/api';
  import { t } from '../lib/boot';
  import { formErrors } from '../app/form-errors.ts';
  import FormAlert from '../app/FormAlert.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Modal from '@tamacat/svelte-ui/Modal.svelte';
  import { STATUSES, type Tenant } from './tenant-api.ts';

  /** Creates a tenant, or changes {@code tenant}. */
  let { tenant, onclose, onsaved }: { tenant?: Tenant; onclose: () => void; onsaved: (x: Tenant) => void } = $props();

  const FIELDS = ['code', 'name', 'description', 'status', 'contactName', 'contactEmail'] as const;
  let f = $state(untrack(() => ({
    code: tenant?.code ?? '',
    name: tenant?.name ?? '',
    description: tenant?.description ?? '',
    status: tenant?.status ?? 'ACTIVE',
    contactName: tenant?.contactName ?? '',
    contactEmail: tenant?.contactEmail ?? '',
  })));
  let error = $state.raw<unknown>(null);
  const errors = $derived(formErrors(error, FIELDS));

  async function save() {
    error = null;
    const body = { ...f, description: f.description || null, contactName: f.contactName || null, contactEmail: f.contactEmail || null };
    try {
      onsaved(tenant ? await api.put<Tenant>(`/api/tenants/${tenant.tenantId}`, body) : await api.post<Tenant>('/api/tenants', body));
    } catch (e) {
      error = e;
    }
  }
</script>

<Modal title={t(tenant ? 'tenant.edit' : 'tenant.create')} {onclose} onconfirm={save}>
  <FormAlert text={errors.general} />
  <div class="grid-2">
    <Field label={t('tenant.code')} help={tenant ? undefined : t('tenant.codeRule')} error={errors.fields.code}>
      <input type="text" bind:value={f.code} disabled={tenant !== undefined} autocomplete="off" spellcheck="false" />
    </Field>
    <Field label={t('field.status')} help={t('tenant.statusHelp')} error={errors.fields.status}>
      <select bind:value={f.status}>{#each STATUSES as s (s)}<option value={s}>{t(`tenant.status.${s}`)}</option>{/each}</select>
    </Field>
  </div>
  <Field label={t('field.name')} error={errors.fields.name}><input type="text" bind:value={f.name} /></Field>
  <Field label={t('field.description')} error={errors.fields.description}><textarea rows="3" bind:value={f.description}></textarea></Field>
  <div class="grid-2">
    <Field label={t('tenant.contactName')} error={errors.fields.contactName}><input type="text" bind:value={f.contactName} autocomplete="off" /></Field>
    <Field label={t('tenant.contactEmail')} error={errors.fields.contactEmail}><input type="email" bind:value={f.contactEmail} autocomplete="off" /></Field>
  </div>
</Modal>
