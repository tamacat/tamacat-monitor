<script lang="ts">
  import { untrack } from 'svelte';
  import { api, ApiError } from '../lib/api';
  import { t } from '../lib/boot';
  import type { TestResult, ZabbixServer } from '../lib/types';
  import { formErrors } from '../app/form-errors.ts';
  import FormAlert from '../app/FormAlert.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import Modal from '@tamacat/svelte-ui/Modal.svelte';
  import Spinner from '@tamacat/svelte-ui/Spinner.svelte';
  import Status from '@tamacat/svelte-ui/Status.svelte';
  import { serverInput } from './server-api.ts';

  /** Registers a server, or changes {@code server}. */
  let { server, onclose, onsaved }: { server?: ZabbixServer; onclose: () => void; onsaved: (s: ZabbixServer) => void } = $props();

  const FIELDS = ['name', 'description', 'dbUrl', 'readUser', 'readPassword', 'writeUser', 'writePassword'] as const;
  let f = $state(untrack(() => serverInput(server)));
  let error = $state.raw<unknown>(null);
  const errors = $derived(formErrors(error, FIELDS));

  let testing = $state(false);
  let tested = $state.raw<{ key: string; result: TestResult } | null>(null);
  // a result is shown only for the connection it was made with
  const connection = $derived(JSON.stringify([f.dbUrl, f.readUser, f.readPassword]));
  const result = $derived(tested?.key === connection ? tested.result : null);

  async function test() {
    const key = connection;
    testing = true;
    tested = null;
    try {
      tested = { key, result: await api.post<TestResult>('/api/servers/test', { serverId: server?.serverId ?? null, dbUrl: f.dbUrl, readUser: f.readUser, readPassword: f.readPassword }) };
    } catch (e) {
      // e.g. a URL the server does not accept: the message of the field
      const messageKey = e instanceof ApiError ? (Object.values(e.fields)[0] ?? e.key) : 'error.internal';
      tested = { key, result: { connected: false, supported: false, messageKey } };
    } finally {
      testing = false;
    }
  }

  async function save() {
    error = null;
    const body = { ...f, writeUser: f.writeUser || null };
    try {
      onsaved(server ? await api.put<ZabbixServer>(`/api/servers/${server.serverId}`, body) : await api.post<ZabbixServer>('/api/servers', body));
    } catch (e) {
      error = e;
    }
  }
</script>

<Modal title={t(server ? 'server.edit' : 'server.create')} wide {onclose} onconfirm={save}>
  <FormAlert text={errors.general} />
  <Field label={t('field.name')} error={errors.fields.name}><input type="text" bind:value={f.name} /></Field>
  <label class="check"><input type="checkbox" bind:checked={f.enabled} />{t('field.enabled')}</label>
  <Field label={t('field.description')} error={errors.fields.description}><textarea rows="2" bind:value={f.description}></textarea></Field>
  <Field label={t('field.dbUrl')} help={t('server.dbUrlHelp')} error={errors.fields.dbUrl}><input type="text" bind:value={f.dbUrl} placeholder="jdbc:mysql://zabbix-db:3306/zabbix" spellcheck="false" /></Field>

  <section aria-label={t('server.readAccount')}>
    <h3>{t('server.readAccount')}</h3>
    <span class="muted small">{t('server.readHelp')}</span>
    <div class="grid-2">
      <Field label={t('field.dbUser')} error={errors.fields.readUser}><input type="text" bind:value={f.readUser} autocomplete="off" /></Field>
      <Field label={t('field.dbPassword')} help={server ? t('server.passwordKeep') : undefined} error={errors.fields.readPassword}>
        <input type="password" bind:value={f.readPassword} autocomplete="new-password" />
      </Field>
    </div>
    <div class="row" aria-live="polite">
      <button type="button" disabled={testing || !f.dbUrl || !f.readUser} onclick={() => void test()}>{#if testing}<Spinner />{:else}<Icon name="refresh" />{/if}{t('server.test')}</button>
      {#if result}
        {#if result.connected && result.supported}<Status tone="ok">{t('server.testOk', { version: result.zabbixVersion ?? '?' })}</Status>
        {:else if result.connected}<Status tone="warn">{t('error.server.unsupported')} ({result.zabbixVersion ?? '?'})</Status>
        {:else}<Status tone="bad">{t(result.messageKey ?? 'error.server.connect')}{result.detail ? `: ${result.detail}` : ''}</Status>{/if}
      {/if}
    </div>
  </section>

  <section aria-label={t('server.writeAccount')}>
    <h3>{t('server.writeAccount')}</h3>
    <span class="muted small">{t('server.writeHelp')}</span>
    <div class="grid-2">
      <Field label={t('field.dbUser')} error={errors.fields.writeUser}><input type="text" bind:value={f.writeUser} autocomplete="off" disabled={f.clearWritePassword} /></Field>
      <Field label={t('field.dbPassword')} help={server?.hasWritePassword ? t('server.passwordKeep') : undefined} error={errors.fields.writePassword}>
        <input type="password" bind:value={f.writePassword} autocomplete="new-password" disabled={f.clearWritePassword} />
      </Field>
    </div>
    {#if server?.hasWritePassword}<label class="check"><input type="checkbox" bind:checked={f.clearWritePassword} />{t('server.clearWrite')}</label>{/if}
    <label class="check"><input type="checkbox" bind:checked={f.readOnly} />{t('server.readOnly')}</label>
    <span class="muted small">{t('server.readOnlyHelp')}</span>
  </section>
</Modal>

<style>
  section {
    display: flex;
    flex-direction: column;
    gap: 8px;
    padding-top: 12px;
    border-top: 1px solid var(--border);
  }
  section > .muted {
    margin-top: -6px;
  }
  .row {
    overflow-wrap: anywhere;
  }
</style>
