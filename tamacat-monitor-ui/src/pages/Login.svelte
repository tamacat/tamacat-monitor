<script lang="ts">
  import { api, ApiError, errorText, setCsrfToken } from '../lib/api';
  import { boot, t, url } from '../lib/boot';
  import { getPasskey, passkeysSupported } from '../lib/webauthn';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';

  interface LoginResponse {
    user?: { mustChangePassword: boolean };
    csrfToken?: string;
    /** the password was right; a second step is due (TOTP / recovery code, or a passkey) */
    mfaRequired?: boolean;
    methods?: ('totp' | 'passkey')[];
  }

  const passkeys = boot.passkeys === true && passkeysSupported();

  let loginId = $state('');
  let password = $state('');
  let code = $state('');
  let error = $state('');
  let busy = $state(false);
  /** how the second step can be done; null: first step */
  let methods = $state.raw<LoginResponse['methods'] | null>(null);
  const totp = $derived(methods?.includes('totp') ?? false);
  const passkeySecond = $derived(passkeys && (methods?.includes('passkey') ?? false));

  const focus = (node: HTMLElement) => node.focus();

  /** Asks the server; leaves for the application unless a second step follows. */
  async function signIn(ask: () => Promise<LoginResponse>) {
    if (busy) return;
    busy = true;
    error = '';
    try {
      const r = await ask();
      if (r.mfaRequired) {
        methods = r.methods ?? ['totp'];
        busy = false;
        password = '';
        return;
      }
      if (r.csrfToken) setCsrfToken(r.csrfToken);
      // stays busy until the next page is shown
      window.location.href = url(r.user?.mustChangePassword ? '/account' : '/');
    } catch (e) {
      error = errorText(e);
      password = '';
      code = '';
      if (e instanceof ApiError && e.key === 'error.mfa.expired') methods = null;
      busy = false;
    }
  }

  function submit(e: SubmitEvent) {
    e.preventDefault();
    if (methods === null) void signIn(() => api.post('/api/login', { loginId, password }));
    else if (totp) void signIn(() => api.post('/api/login/mfa', { code }));
  }

  /** Sign-in with a passkey alone, or the second step with one of the user's passkeys. */
  const withPasskey = (path: string) => signIn(async () => {
    const credential = await getPasskey(await api.post(`${path}/options`));
    return api.post(path, { credential });
  });

  function back() {
    methods = null;
    error = '';
    code = '';
  }
</script>

<main>
  <form class="card" onsubmit={submit} novalidate>
    <h1>{t('app.title')}</h1>
    {#if error}<Alert tone="bad">{error}</Alert>{/if}
    {#if methods === null}
      <Field label={t('field.loginId')}>
        <input {@attach focus} type="text" bind:value={loginId} autocomplete="username" autocapitalize="none" spellcheck="false" />
      </Field>
      <Field label={t('field.password')}><input type="password" bind:value={password} autocomplete="current-password" /></Field>
      <button type="submit" class="primary" disabled={busy}>{t('login.submit')}</button>
      {#if passkeys}
        <span class="or muted small">{t('login.or')}</span>
        <button type="button" disabled={busy} onclick={() => void withPasskey('/api/login/passkey')}><Icon name="key" />{t('login.passkey')}</button>
      {/if}
    {:else}
      {#if passkeySecond}
        <span>{t(totp ? 'login.passkeySecondHelp' : 'login.passkeySecondOnly')}</span>
        <button type="button" class={totp ? '' : 'primary'} disabled={busy} onclick={() => void withPasskey('/api/login/mfa/passkey')}><Icon name="key" />{t('login.usePasskey')}</button>
      {/if}
      {#if totp}
        <Field label={t('mfa.code')} help={t('mfa.codeHelp')}>
          <input {@attach focus} type="text" bind:value={code} autocomplete="one-time-code" autocapitalize="none" spellcheck="false" />
        </Field>
        <button type="submit" class="primary" disabled={busy}>{t('login.submit')}</button>
      {:else if !passkeySecond}
        <Alert tone="bad">{t('error.passkey.unsupported')}</Alert>
      {/if}
      <button type="button" class="ghost" disabled={busy} onclick={back}>{t('login.back')}</button>
    {/if}
  </form>
  <p class="muted small">{t('app.notice')}</p>
</main>

<style>
  main {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 16px;
    height: 100%;
    padding: 12vh 16px 16px;
    overflow: auto;
  }
  form {
    display: flex;
    flex-direction: column;
    gap: 14px;
    width: 100%;
    max-width: 360px;
    padding: 24px;
  }
  form > button {
    justify-content: center;
  }
  .or {
    text-align: center;
  }
  p {
    max-width: 360px;
    margin: 0;
    text-align: center;
  }
</style>
