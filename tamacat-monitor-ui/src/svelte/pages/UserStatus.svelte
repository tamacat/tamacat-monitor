<script lang="ts">
  import type { User } from '../../lib/types';
  import Status from '../ui/Status.svelte';
  import { isLocked, statusText } from './user-api.ts';

  let { user }: { user: User } = $props();
</script>

<Status tone={!user.enabled ? 'off' : isLocked(user) ? 'warn' : user.mustChangePassword ? 'info' : 'ok'}>{statusText(user)}</Status>
