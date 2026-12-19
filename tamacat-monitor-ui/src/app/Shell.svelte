<script lang="ts">
  import { tick, type Snippet } from 'svelte';
  import { MediaQuery } from 'svelte/reactivity';

  import { api, errorText } from '../lib/api';
  import { boot, hasRole, t, url } from '../lib/boot';
  import Alert from '@tamacat/svelte-ui/Alert.svelte';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';
  import Menu from '@tamacat/svelte-ui/Menu.svelte';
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
  // On a narrow page the navigation lies over the page and starts closed; beside it, the choice is kept in the browser.
  const NAV = 'tmon.nav';
  const narrow = new MediaQuery('max-width: 860px');
  let over = $state(false);
  let beside = $state(stored() !== 'closed');
  const open = $derived(narrow.current ? over : beside);
  let toggle = $state<HTMLButtonElement>();
  let closer = $state<HTMLButtonElement>();

  function stored(): string | null {
    try {
      return window.localStorage.getItem(NAV);
    } catch {
      return null; // storage unavailable
    }
  }

  async function show(value: boolean) {
    if (narrow.current) {
      over = value;
      await tick();
      (value ? closer : toggle)?.focus();
      return;
    }
    beside = value;
    try {
      window.localStorage.setItem(NAV, value ? 'open' : 'closed');
    } catch {
      // storage unavailable: for this page only
    }
  }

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
      } else {
        display = true;
      }
    } catch (e) {
      flash('bad', errorText(e));
    }
  }
</script>

<svelte:window onkeydown={(e) => { if (e.key === 'Escape' && over && narrow.current) void show(false); }} />

<div class="frame">
  {#if navigation}
    <aside class:over class:closed={!beside}>
      <div class="top">
        <a class="brand" href={url('/')}>{t('app.title')}</a>
        <button bind:this={closer} type="button" class="ghost icon close" aria-label={t('ui.close')} title={t('ui.close')} onclick={() => void show(false)}><Icon name="close" /></button>
      </div>
      <nav id="navigation" aria-label={t('ui.navigation')}>
        {#each sections as s (s.title)}
          <div class:category={s.title}>
            {#if s.title}<h2>{t(s.title)}</h2>{/if}
            {#each s.links as [key, href] (href)}
              <a href={url(href)} aria-current={href === active ? 'page' : undefined}>{t(key)}</a>
            {/each}
          </div>
        {/each}
      </nav>
      <p>{t('app.notice')}</p>
    </aside>
    {#if over}<button type="button" class="veil" tabindex="-1" aria-label={t('ui.close')} onclick={() => void show(false)}></button>{/if}
  {/if}

  <div class="main">
    <header>
      {#if navigation}<button bind:this={toggle} type="button" class="ghost icon" aria-label={t('ui.navigation')} title={t('ui.navigation')} aria-expanded={open} aria-controls="navigation" onclick={() => void show(!open)}><Icon name="menu" /></button>{/if}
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
    border-right: 1px solid var(--border);
  }
  aside a {
    color: inherit;
    text-decoration: none;
  }
  aside :focus-visible {
    outline-color: var(--sidebar-fg);
    outline-offset: -2px;
  }
  aside.closed {
    display: none;
  }
  .top {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding-right: 8px;
  }
  .top .close {
    display: none;
    color: inherit;
  }
  .top .close:hover {
    background: var(--sidebar-hover);
  }
  aside .brand {
    padding: 12px 18px;
    font-size: var(--fs-l);
    font-weight: 650;
    color: var(--sidebar-strong);
  }
  aside nav {
    flex: 1 0 auto;
    padding: 0 8px;
  }
  aside nav a {
    display: block;
    padding: var(--pad) 10px;
    border-radius: var(--radius-control);
  }
  aside nav a:hover {
    background: var(--sidebar-hover);
  }
  aside nav a[aria-current] {
    background: var(--sidebar-active);
    color: var(--sidebar-strong);
    font-weight: 600;
  }
  /* a line above, a strong heading, its pages set in */
  .category {
    margin-top: 10px;
    padding-top: 10px;
    border-top: 1px solid var(--sidebar-active);
  }
  .category h2 {
    padding: 2px 10px 4px;
    font-size: var(--fs);
    font-weight: 700;
    color: var(--sidebar-strong);
  }
  .category a {
    margin-left: 12px;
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
    padding: 4px 8px;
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
  .veil {
    display: none;
  }

  @media (max-width: 860px) {
    main {
      padding: 12px;
    }
    aside,
    aside.closed {
      display: flex;
      position: fixed;
      inset: 0 auto 0 0;
      width: 220px;
      z-index: 20;
      visibility: hidden;
      translate: -100% 0;
      transition: translate 0.15s, visibility 0.15s;
    }
    aside.over {
      visibility: visible;
      transition: translate 0.15s; /* visible at once: it gets the focus */
      translate: 0 0;
    }
    .top .close {
      display: inline-flex;
    }
    .veil,
    .veil:hover:not(:disabled) {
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
