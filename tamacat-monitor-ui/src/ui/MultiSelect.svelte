<script lang="ts">
  import Icon from './Icon.svelte';
  import Popover from './Popover.svelte';

  /** Several of a short list of options (long lists: RemoteSelect). Nothing chosen shows the placeholder. */
  let { options, values, onchange, placeholder, label, empty }: {
    options: { value: string; label: string; description?: string }[];
    values: string[];
    onchange: (values: string[]) => void;
    placeholder: string;
    label: string;
    empty?: string;
  } = $props();

  const text = $derived(options.filter((o) => values.includes(o.value)).map((o) => o.label).join(', ') || placeholder);
</script>

<Popover label={`${label}: ${text}`}>
  {#snippet trigger()}<span class="text">{text}</span><Icon name="down" />{/snippet}
  {#snippet children()}
    {#each options as o (o.value)}
      <label class="check">
        <input type="checkbox" checked={values.includes(o.value)} onchange={(e) => onchange(e.currentTarget.checked ? [...values, o.value] : values.filter((v) => v !== o.value))} />
        {o.label}{#if o.description}<span class="muted small">{o.description}</span>{/if}
      </label>
    {:else}
      <p class="muted">{empty}</p>
    {/each}
  {/snippet}
</Popover>

<style>
  .text {
    max-width: 220px;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  label {
    display: flex;
    padding: var(--pad) 8px;
    border-radius: 6px;
  }
  label:hover {
    background: var(--surface-2);
  }
  p {
    margin: 4px 8px;
  }
</style>
