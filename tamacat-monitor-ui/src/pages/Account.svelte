<script lang="ts">
  import { api, errorText } from '../lib/api';
  import { boot, t } from '../lib/boot';
  import { flash } from '../app/flash.svelte.ts';
  import Shell from '../app/Shell.svelte';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Field from '@tamacat/svelte-ui/Field.svelte';
  import Section from '@tamacat/svelte-ui/Section.svelte';
  import AccountMfa from './AccountMfa.svelte';
  import AccountPasskeys from './AccountPasskeys.svelte';
  import AccountPassword from './AccountPassword.svelte';
  import { LOCALES } from './user-api.ts';
  import UserRoles from './UserRoles.svelte';

  const user = boot.user!;
  // nothing else can be used before the password was changed
  const forced = user.mustChangePassword;
  let locale = $state(boot.locale);

  async function saveLocale() {
    try {
      await api.put('/api/me/locale', { locale });
      window.location.reload();
    } catch (e) {
      flash('bad', errorText(e));
    }
  }
</script>

<Shell active="/account" navigation={!forced} title={t('nav.account')} path={[{ text: t('nav.account'), href: '/account' }]}>
  {#if forced}<Alert tone="warn"><b>{t('account.mustChange.title')}</b> {t('account.mustChange')}</Alert>{/if}
  <Section title={t('account.profile')}>
    <dl class="facts">
      <div><dt>{t('field.loginId')}</dt><dd>{user.loginId}</dd></div>
      <div><dt>{t('field.displayName')}</dt><dd>{user.displayName}</dd></div>
      <div><dt>{t('field.roles')}</dt><dd><UserRoles {user} /></dd></div>
    </dl>
  </Section>
  {#if !forced}
    <Section title={t('nav.language')}>
      <div class="row">
        <Field group label={t('field.locale')}>
          <select bind:value={locale} aria-label={t('field.locale')}>{#each Object.entries(LOCALES) as [value, label] (value)}<option {value}>{label}</option>{/each}</select>
        </Field>
        <span class="save"><button type="button" disabled={locale === boot.locale} onclick={() => void saveLocale()}>{t('action.save')}</button></span>
      </div>
    </Section>
  {/if}
  <AccountPassword {forced} />
  {#if !forced}
    <AccountMfa />
    <AccountPasskeys />
  {/if}
</Shell>

<style>
  .save {
    align-self: flex-end;
  }
</style>
