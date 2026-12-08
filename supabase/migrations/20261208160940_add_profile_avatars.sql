-- Add profile picture storage reference.
alter table public.profiles
    add column if not exists avatar_path text;

-- Profile pictures are stored separately from post images.
insert into storage.buckets (
    id,
    name,
    public,
    file_size_limit,
    allowed_mime_types
)
values (
    'avatars',
    'avatars',
    true,
    1048576,
    array['image/jpeg']
)
on conflict (id) do nothing;

-- Users can upload only inside their own directory.
create policy "Users can upload their own avatars"
on storage.objects
for insert
to authenticated
with check (
    bucket_id = 'avatars'
    and (storage.foldername(name))[1] = auth.uid()::text
);

-- Allow users to access their own storage objects.
create policy "Users can select their own avatars"
on storage.objects
for select
to authenticated
using (
    bucket_id = 'avatars'
    and (storage.foldername(name))[1] = auth.uid()::text
);

-- Allow users to delete their previous pictures.
create policy "Users can delete their own avatars"
on storage.objects
for delete
to authenticated
using (
    bucket_id = 'avatars'
    and (storage.foldername(name))[1] = auth.uid()::text
);

-- Extend the existing private profile endpoint.
-- DROP is required because the return type is changing.
drop function public.get_my_profile();

create function public.get_my_profile()
returns table (
    id uuid,
    username text,
    karma integer,
    is_banned boolean,
    created_at timestamptz,
    onboarding_completed boolean,
    avatar_path text
)
language sql
stable
security definer
set search_path = ''
as $function$
    select
        p.id,
        p.username,
        p.karma,
        p.is_banned,
        p.created_at,
        p.onboarding_completed,
        p.avatar_path
    from public.profiles p
    where p.id = auth.uid();
$function$;

revoke all on function public.get_my_profile()
    from public, anon, authenticated, service_role;

grant execute on function public.get_my_profile()
    to authenticated;

create or replace function public.update_my_profile(
    p_username text,
    p_avatar_path text default null
)
returns void
language plpgsql
security definer
set search_path = ''
as $function$
begin
    if auth.uid() is null then
        raise exception 'Not authenticated';
    end if;

    if p_username is null
        or char_length(btrim(p_username)) < 1
        or char_length(btrim(p_username)) > 30
    then
        raise exception 'Username must contain 1-30 characters';
    end if;

    if p_avatar_path is not null then
        if not exists (
            select 1
            from storage.objects o
            where o.bucket_id = 'avatars'
              and o.name = p_avatar_path
              and (storage.foldername(o.name))[1]
                  = auth.uid()::text
        ) then
            raise exception 'Invalid avatar path';
        end if;
    end if;

    update public.profiles
    set username = btrim(p_username),
        avatar_path = coalesce(p_avatar_path, avatar_path)
    where id = auth.uid();

    if not found then
        raise exception 'Profile not found';
    end if;
end;
$function$;

revoke all on function public.update_my_profile(text, text)
    from public, anon, authenticated;

grant execute on function public.update_my_profile(text, text)
    to authenticated;

notify pgrst, 'reload schema';