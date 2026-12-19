<script lang="ts">
  import { t } from '../lib/boot';
  import Modal from '@tamacat/svelte-ui/Modal.svelte';
  import { loadDisplay, MODES, saveDisplay, THEMES } from './display.ts';

  let { onclose }: { onclose: () => void } = $props();
  let value = $state(loadDisplay());
</script>

<Modal title={t('display.title')} {onclose} onconfirm={() => { saveDisplay($state.snapshot(value)); onclose(); }}>
  <fieldset>
    <legend>{t('display.theme')}</legend>
    {#each THEMES as x (x)}<label class="check"><input type="radio" name="theme" bind:group={value.theme} value={x} />{t(`display.theme.${x}`)}</label>{/each}
  </fieldset>
  <fieldset>
    <legend>{t('display.mode')}</legend>
    {#each MODES as x (x)}<label class="check"><input type="radio" name="mode" bind:group={value.mode} value={x} />{t(`display.mode.${x}`)}</label>{/each}
  </fieldset>
  <span class="muted small">{t('display.storedInBrowser')}</span>
</Modal>

<style>
  fieldset {
    display: flex;
    flex-wrap: wrap;
    gap: 6px 18px;
    margin: 0;
    padding: 0;
    border: 0;
  }
  legend {
    padding: 0;
    margin-bottom: 4px;
    font-weight: 600;
  }
</style>
