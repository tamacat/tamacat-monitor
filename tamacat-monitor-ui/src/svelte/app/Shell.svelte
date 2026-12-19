<script lang="ts">
  import type { Snippet } from 'svelte';

  import { api, errorText } from '../../lib/api';
  import { boot, hasRole, t, url } from '../../lib/boot';
  import Alert from '../ui/Alert.svelte';
  import Icon from '../ui/Icon.svelte';
  import Menu from '../ui/Menu.svelte';
  import DisplaySettings from './DisplaySettings.svelte';
  import { dismiss, flash, flashes } from './flash.svelte.ts';

  /** Page frame: navigation, path, user menu and messages. The content scrolls, or fills the height. */
  let { active, path, title, navigation = true, description, actions, children }: {
    /** path of the active navigation item */
    active: string;
    /** pages between the home page and this one, which is the last */
    path: { text: string; href: string }[];
    title: string;
    /** false: the other pages cannot be used yet */
    navigation?: boolean;
    description?: Snippet;
    actions?: Snippet;
    children: Snippet;
  } = $props();

  const admin = hasRole('SYSTEM_ADMIN') || hasRole('SERVER_ADMIN');
  const sections = [
    { title: '', links: [['nav.home', '/']] },
    {
      title: 'nav.monitoring',
      links: [
        ['nav.problems', '/problems'], ['nav.hosts', '/hosts'], ['nav.latest', '/latest'], ['nav.hostgroups', '/hostgroups'],
        ['nav.items', '/items'], ['nav.alerts', '/alerts'], ...(admin ? [['nav.proxies', '/proxies']] : []),
      ],
    },
    ...(admin ? [{ title: 'nav.configuration', links: [['nav.actions', '/actions']] }] : []),
    ...(hasRole('SYSTEM_ADMIN') ? [{ title: 'nav.administration', links: [['nav.servers', '/servers'], ['nav.users', '/users'], ['nav.tenants', '/tenants']] }] : []),
  ];

  let display = $state(false);
  let nav = $state(false);

  async function onMenu(id: string) {
    try {
      if (id === 'logout') {
        await api.post('/api/logout');
        window.location.href = url('/login');
      } else if (id === 'en' || id === 'ja') {
        await api.put('/api/me/locale', { locale: id });
        window.location.reload();
      } else if (id === 'account') {
        window.location.href = url('/account');
      } else if (id === 'classic') {
        // this page in the Cloudscape version
        const q = new URLSearchParams(window.location.search);
        q.set('ui', 'classic');
        window.location.search = q.toString();
      } else {
        display = true;
      }
    } catch (e) {
      flash('bad', errorText(e));
    }
  }
</script>

<svelte:window onkeydown={(e) => { if (e.key === 'Escape') nav = false; }} />

<div class="frame">
  {#if navigation}
    <aside class:open={nav}>
      <a class="brand" href={url('/')}>{t('app.title')}</a>
      <nav id="navigation" aria-label={t('ui.navigation')}>
        {#each sections as s (s.title)}
          {#if s.title}<h2>{t(s.title)}</h2>{/if}
          {#each s.links as [key, href] (href)}
            <a href={url(href)} aria-current={href === active ? 'page' : undefined}>{t(key)}</a>
          {/each}
        {/each}
      </nav>
      <p>{t('app.notice')}</p>
    </aside>
    {#if nav}<button type="button" class="veil" aria-label={t('ui.close')} onclick={() => (nav = false)}></button>{/if}
  {/if}

  <div class="main">
    <header>
      {#if navigation}<span class="toggle"><button type="button" class="ghost icon" aria-label={t('ui.navigation')} aria-expanded={nav} aria-controls="navigation" onclick={() => (nav = true)}><Icon name="menu" /></button></span>{/if}
      <nav class="path" aria-label={t('nav.breadcrumbs')}>
        {#each [{ text: t('nav.home'), href: '/' }, ...path] as p, i (i)}
          {#if i > 0}<span class="muted" aria-hidden="true">/</span>{/if}
          {#if i === path.length}<span class="here" aria-current="page">{p.text}</span>{:else}<a href={url(p.href)}>{p.text}</a>{/if}
        {/each}
      </nav>
      {#if boot.user}
        <Menu
          align="end"
          buttonClass="ghost"
          onselect={onMenu}
          items={[
            { id: 'account', text: t('nav.account') },
            { id: 'display', text: t('display.title') },
            { id: 'classic', text: t('ui.classic') },
            { id: 'en', text: 'English', checked: boot.locale === 'en', separated: true },
            { id: 'ja', text: '日本語', checked: boot.locale === 'ja' },
            { id: 'logout', text: t('nav.logout'), separated: true },
          ]}>
          {#snippet trigger()}<Icon name="user" />{boot.user?.displayName}<Icon name="down" />{/snippet}
        </Menu>
      {/if}
    </header>
    <main>
      {#if flashes.length > 0}
        <div class="flashes">
          {#each flashes as f (f.id)}<Alert tone={f.tone} onclose={() => dismiss(f.id)}>{f.text}</Alert>{/each}
        </div>
      {/if}
      <div class="title">
        <div>
          <h1>{title}</h1>
          {#if description}<div class="muted description">{@render description()}</div>{/if}
        </div>
        {#if actions}<div class="row">{@render actions()}</div>{/if}
      </div>
      {@render children()}
    </main>
  </div>
</div>
{#if display}<DisplaySettings onclose={() => (display = false)} />{/if}

<style>
  .frame {
    display: flex;
    height: 100%;
  }
  aside {
    flex: 0 0 200px;
    display: flex;
    flex-direction: column;
    overflow: auto;
    background: var(--sidebar);
    color: var(--sidebar-fg);
  }
  aside a {
    color: inherit;
    text-decoration: none;
  }
  aside :focus-visible {
    outline-color: var(--sidebar-fg);
    outline-offset: -2px;
  }
  aside .brand {
    padding: 12px 18px;
    font-size: var(--fs-l);
    font-weight: 650;
    color: #fff;
  }
  aside nav {
    flex: 1 0 auto;
    display: flex;
    flex-direction: column;
    padding: 0 8px;
  }
  aside nav a {
    padding: var(--pad) 10px;
    border-radius: 6px;
  }
  aside nav a:hover {
    background: rgb(255 255 255 / 7%);
  }
  aside nav a[aria-current] {
    background: var(--sidebar-active);
    color: #fff;
    font-weight: 600;
  }
  aside h2 {
    margin: 14px 10px 4px;
    font-size: var(--fs-s);
    font-weight: 600;
    color: var(--sidebar-dim);
  }
  aside p {
    margin: 0;
    padding: 16px 18px;
    font-size: 11px;
    color: var(--sidebar-dim);
  }

  .main {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
  }
  header {
    flex: none;
    display: flex;
    align-items: center;
    gap: 8px;
    min-height: 40px;
    padding: 4px 8px 4px 20px;
    background: var(--surface);
    border-bottom: 1px solid var(--border);
  }
  .path {
    flex: 1;
    min-width: 0;
    display: flex;
    gap: 8px;
    overflow: hidden;
    white-space: nowrap;
  }
  .path a {
    flex: none;
    text-decoration: none;
  }
  .path a:hover {
    text-decoration: underline;
  }
  .here {
    overflow: hidden;
    text-overflow: ellipsis;
  }
  main {
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
    gap: 12px;
    padding: 16px 20px 20px;
    overflow: auto;
  }
  /* seen also when the page is scrolled */
  .flashes {
    position: sticky;
    top: 0;
    z-index: 5;
    display: flex;
    flex-direction: column;
    gap: 8px;
  }
  .title {
    display: flex;
    flex-wrap: wrap;
    align-items: flex-start;
    justify-content: space-between;
    gap: 8px 16px;
  }
  .description {
    margin-top: 2px;
    overflow-wrap: anywhere;
  }
  .toggle,
  .veil {
    display: none;
  }

  @media (max-width: 860px) {
    .toggle {
      display: block;
    }
    header {
      padding-left: 8px;
    }
    main {
      padding: 12px;
    }
    aside {
      position: fixed;
      inset: 0 auto 0 0;
      width: 220px;
      z-index: 20;
      visibility: hidden;
      translate: -100% 0;
      transition: translate 0.15s, visibility 0.15s;
    }
    aside.open {
      visibility: visible;
      translate: 0 0;
    }
    .veil {
      display: block;
      position: fixed;
      inset: 0;
      z-index: 19;
      border: 0;
      border-radius: 0;
      background: rgb(10 15 25 / 45%);
    }
  }
</style>
