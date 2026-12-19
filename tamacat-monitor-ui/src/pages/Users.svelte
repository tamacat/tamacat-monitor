<script lang="ts">
  import UserDetail from './UserDetail.svelte';
  import UserList from './UserList.svelte';

  const id = Number(new URLSearchParams(window.location.search).get('id'));
</script>

{#if id}<UserDetail userId={id} />{:else}<UserList />{/if}
