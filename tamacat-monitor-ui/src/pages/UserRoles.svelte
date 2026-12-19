<script lang="ts">
  import { t } from '../lib/boot';
  import type { User } from '../lib/types';
  import Badge from '@tamacat/svelte-ui/Badge.svelte';

  let { user }: { user: Pick<User, 'roles'> } = $props();
</script>

{#each user.roles as r (r)}<Badge tone={r === 'SYSTEM_ADMIN' ? 'bad' : r === 'SERVER_ADMIN' ? 'accent' : 'muted'}>{t(`role.${r}`)}</Badge>{' '}{/each}
