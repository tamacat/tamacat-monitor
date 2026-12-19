<script lang="ts" module>
  export interface Choice {
    value: string;
    label: string;
    description?: string;
    disabled?: boolean;
  }
  /** Choices whose name contains the text (empty: the first ones by name). */
  export type ChoiceSearch = (text: string, limit: number) => Promise<Choice[]>;
  /** Choices shown at a time; when there are more, the user narrows the search. */
  export const SEARCH_LIMIT = 50;
</script>

<script lang="ts">
  import { onMount } from 'svelte';
  import Icon from './Icon.svelte';
  import Spinner from './Spinner.svelte';
  import { fill, labels } from './labels.ts';

  /**
   * The list of RemoteSelect and RemoteMultiSelect: searches on the server as the user types, starting
   * when it is shown.
   */
  let { search, chosen, onpick, label, errorText }: {
    search: ChoiceSearch;
    /** values marked as chosen */
    chosen: string[];
    onpick: (c: Choice) => void;
    label: string;
    errorText?: (e: unknown) => string;
  } = $props();

  const id = $props.id();
  let input: HTMLInputElement;
  let text = $state('');
  let options = $state.raw<Choice[]>([]);
  let status = $state<'loading' | 'done' | 'error'>('loading');
  let error = $state('');
  let current = $state(0);
  let seq = 0;
  let timer: ReturnType<typeof setTimeout> | undefined;

  function load(delay: number) {
    clearTimeout(timer);
    const n = ++seq;
    status = 'loading';
    timer = setTimeout(async () => {
      try {
        const r = await search(text.trim(), SEARCH_LIMIT);
        // an answer to an earlier text may arrive later
        if (n !== seq) return;
        options = r;
        current = Math.max(0, r.findIndex((o) => !o.disabled));
        status = 'done';
      } catch (e) {
        if (n !== seq) return;
        options = [];
        error = errorText?.(e) ?? labels.error;
        status = 'error';
      }
    }, delay);
  }

  onMount(() => {
    load(0);
    return () => {
      seq++;
      clearTimeout(timer);
    };
  });

  export function focus() {
    input.focus();
  }

  function pick(o: Choice | undefined) {
    if (o && !o.disabled) onpick(o);
  }

  function onkeydown(e: KeyboardEvent) {
    // Enter and the arrows belong to the input method while it converts
    if (e.isComposing) return;
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      if (options.length === 0) return;
      current = (current + (e.key === 'ArrowDown' ? 1 : -1) + options.length) % options.length;
      document.getElementById(`${id}-${current}`)?.scrollIntoView({ block: 'nearest' });
    } else if (e.key === 'Enter') {
      // not the form around it
      e.preventDefault();
      if (status === 'done') pick(options[current]);
    }
  }
</script>

<input bind:this={input} type="search" role="combobox" aria-expanded="true" aria-controls="{id}-list" aria-autocomplete="list" aria-label={labels.searchPlaceholder}
  aria-activedescendant={status === 'done' && options.length > 0 ? `${id}-${current}` : undefined}
  placeholder={labels.searchPlaceholder} bind:value={text} oninput={() => load(300)} {onkeydown} />
<ul id="{id}-list" role="listbox" aria-label={label} aria-busy={status === 'loading'}>
  {#each options as o, i (o.value)}
    <!-- the keyboard works on the input (aria-activedescendant) -->
    <!-- svelte-ignore a11y_click_events_have_key_events -->
    <li id="{id}-{i}" role="option" aria-selected={chosen.includes(o.value)} aria-disabled={o.disabled} class:current={i === current} onclick={() => pick(o)}>
      <span class="mark">{#if chosen.includes(o.value)}<Icon name="check" />{/if}</span>
      <span>{o.label}{#if o.description}<br /><span class="muted small">{o.description}</span>{/if}</span>
    </li>
  {/each}
</ul>
<p class="muted small" role="status">
  {#if status === 'loading'}<Spinner /> {labels.searching}
  {:else if status === 'error'}<span class="bad">{error}</span>
  {:else if options.length === 0}{labels.noMatch}
  {:else if options.length >= SEARCH_LIMIT}{fill(labels.moreChoices, { n: SEARCH_LIMIT })}{/if}
</p>

<style>
  input {
    width: 100%;
    min-width: 240px;
  }
  ul {
    list-style: none;
    margin: 6px 0 0;
    padding: 0;
    max-height: 280px;
    max-width: 460px;
    overflow: auto;
  }
  li {
    display: flex;
    gap: 4px;
    padding: var(--pad) 8px var(--pad) 4px;
    border-radius: 6px;
    cursor: pointer;
    overflow-wrap: anywhere;
  }
  li:hover {
    background: var(--surface-2);
  }
  li.current {
    background: var(--accent-bg);
  }
  li[aria-disabled='true'] {
    cursor: not-allowed;
    color: var(--fg-3);
  }
  .mark {
    flex: none;
    width: 16px;
    height: 16px;
  }
  p {
    margin: 4px 6px;
    max-width: 320px;
  }
  .bad {
    color: var(--bad);
  }
</style>
