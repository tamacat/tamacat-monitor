<script lang="ts">
  import { t } from '../lib/boot';
  import Icon from '@tamacat/svelte-ui/Icon.svelte';

  let { tags = $bindable() }: { tags: { tag: string; value: string }[] } = $props();
</script>

{#each tags as x, i (i)}
  <div class="line">
    <input type="text" bind:value={x.tag} aria-label="{t('field.tag')} {i + 1}" placeholder={t('field.tag')} />
    <input type="text" bind:value={x.value} aria-label="{t('field.value')} {i + 1}" placeholder={t('field.value')} />
    <button type="button" class="ghost icon" aria-label="{t('action.remove')} {i + 1}" onclick={() => tags.splice(i, 1)}><Icon name="close" /></button>
  </div>
{:else}
  <span class="muted">{t('host.noTags')}</span>
{/each}
<button type="button" onclick={() => tags.push({ tag: '', value: '' })}>{t('action.add')}</button>

<style>
  .line {
    display: grid;
    grid-template-columns: 1fr 1fr auto;
    gap: 8px;
    width: 100%;
  }
  input {
    min-width: 0;
  }
</style>
