-- ============================================================
-- Migration: Blocking users
-- ============================================================

-- Table for tracking blocked users
create table if not exists public.user_blocks (
  blocker_id  uuid not null references public.profiles(id) on delete cascade,
  blocked_id  uuid not null references public.profiles(id) on delete cascade,
  created_at  timestamptz not null default now(),
  primary key (blocker_id, blocked_id),
  check (blocker_id <> blocked_id)
);

-- Fast lookups when filtering out posts/comments from blocked users
create index if not exists idx_user_blocks_blocked on public.user_blocks (blocked_id);

-- Security
alter table public.user_blocks enable row level security;

drop policy if exists "Users can view their own blocks" on public.user_blocks;
create policy "Users can view their own blocks"
  on public.user_blocks for select
  to authenticated
  using (auth.uid() = blocker_id);

-- Function for blocking and unblocking users
create or replace function public.block_user(
  p_blocked_user_id uuid
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_blocker_id uuid := auth.uid();
begin
  if v_blocker_id is null then
    raise exception 'Not authenticated';
  end if;

  if p_blocked_user_id is null then
    raise exception 'Target user ID is required';
  end if;

  if v_blocker_id = p_blocked_user_id then
    raise exception 'Cannot block yourself';
  end if;

  insert into public.user_blocks (blocker_id, blocked_id)
  values (v_blocker_id, p_blocked_user_id)
  on conflict (blocker_id, blocked_id) do nothing;
end;
$$;

create or replace function public.unblock_user(
  p_blocked_user_id uuid
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_blocker_id uuid := auth.uid();
begin
  if v_blocker_id is null then
    raise exception 'Not authenticated';
  end if;

  delete from public.user_blocks
  where blocker_id = v_blocker_id
    and blocked_id = p_blocked_user_id;
end;
$$;

-- Permissions
revoke all on function public.block_user(uuid) from public;
grant execute on function public.block_user(uuid) to authenticated;

revoke all on function public.unblock_user(uuid) from public;
grant execute on function public.unblock_user(uuid) to authenticated;

notify pgrst, 'reload schema';