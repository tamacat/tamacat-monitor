<script lang="ts">
  import Icon from './Icon.svelte';
  import Popover from './Popover.svelte';
  import SearchList, { type Choice, type ChoiceSearch } from './SearchList.svelte';
  import { labels } from './labels.ts';

  /** Several of many choices, searched on the server and never read in full; the chosen ones follow the button. */
  let { values, onchange, search, placeholder, label, disabled = false, chips = true, errorText }: {
    values: Choice[];
    onchange: (values: Choice[]) => void;
    search: ChoiceSearch;
    placeholder: string;
    label: string;
    disabled?: boolean;
    /** false: the chosen ones are shown elsewhere */
    chips?: boolean;
    errorText?: (e: unknown) => string;
  } = $props();

  let list = $state<SearchList>();
  const without = (c: Choice) => values.filter((v) => v.value !== c.value);
  const toggle = (c: Choice) => onchange(values.some((v) => v.value === c.value) ? without(c) : [...values, c]);
</script>

<div class="row">
  <Popover label={`${label}: ${placeholder}`} {disabled} onopen={() => list?.focus()}>
    {#snippet trigger()}{placeholder}<Icon name="down" />{/snippet}
    {#snippet children()}
      <SearchList bind:this={list} {search} {label} {errorText} chosen={values.map((v) => v.value)} onpick={toggle} />
    {/snippet}
  </Popover>
  {#each chips ? values : [] as v (v.value)}
    <span class="chip">{v.label}{#if !disabled}<button type="button" class="ghost" aria-label="{labels.clear}: {v.label}" onclick={() => onchange(without(v))}><Icon name="close" /></button>{/if}</span>
  {/each}
</div>
