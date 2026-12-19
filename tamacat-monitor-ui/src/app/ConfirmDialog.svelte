<script lang="ts">
  import { errorText } from '../lib/api';
  import Modal from '@tamacat/svelte-ui/Modal.svelte';
  import FormAlert from './FormAlert.svelte';

  /** Asks before something that cannot be undone, then does it; a failure is shown in the dialog. */
  let { title, text, confirmLabel, run, ondone, onclose }: {
    title: string;
    text: string;
    confirmLabel: string;
    run: () => Promise<unknown>;
    ondone: () => void;
    onclose: () => void;
  } = $props();

  let error = $state('');

  async function confirm() {
    error = '';
    try {
      await run();
    } catch (e) {
      error = errorText(e);
      return;
    }
    ondone();
  }
</script>

<Modal {title} {confirmLabel} danger {onclose} onconfirm={confirm}>
  <span>{text}</span>
  <FormAlert text={error} />
</Modal>
