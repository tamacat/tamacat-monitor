<script lang="ts">
  import Icon from './Icon.svelte';
  import Popover from './Popover.svelte';
  import SearchList, { type Choice, type ChoiceSearch } from './SearchList.svelte';
  import { labels } from './labels.ts';

  /** One of many choices (hosts, host groups, ...), searched on the server and never read in full. */
  let { value, onchange, search, placeholder, label, clearable = false, disabled = false, errorText }: {
    value: Choice | null;
    onchange: (c: Choice | null) => void;
    search: ChoiceSearch;
    placeholder: string;
    label: string;
    clearable?: boolean;
    disabled?: boolean;
    errorText?: (e: unknown) => string;
  } = $props();

  let list = $state<SearchList>();
</script>

<span class="group">
  <Popover label={`${label}: ${value?.label ?? placeholder}`} {disabled} onopen={() => list?.focus()}>
    {#snippet trigger()}<span class="text">{value?.label ?? placeholder}</span><Icon name="down" />{/snippet}
    {#snippet children(close)}
      <SearchList bind:this={list} {search} {label} {errorText} chosen={value ? [value.value] : []} onpick={(c) => { close(); onchange(c); }} />
    {/snippet}
  </Popover>
  {#if clearable && value && !disabled}
    <button type="button" class="ghost icon" aria-label="{labels.clear}: {label}" onclick={() => onchange(null)}><Icon name="close" /></button>
  {/if}
</span>

<style>
  .group {
    display: inline-flex;
    align-items: center;
    max-width: 100%;
  }
  .text {
    max-width: 320px;
    overflow: hidden;
    text-overflow: ellipsis;
  }
</style>
