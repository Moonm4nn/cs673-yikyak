
-- Retrieve an individual post with its associated metadata.
-- Maintain the existing authenticated RPC security boundary.

create or replace function public.get_post(
    p_post_id uuid
)
returns table (
    id uuid,
    user_id uuid,
    username text,
    content text,
    post_type text,
    location extensions.geography,
    score integer,
    comment_count integer,
    is_removed boolean,
    created_at timestamptz,
    my_vote smallint,
    event_start_at timestamptz,
    event_end_at timestamptz,
    image_path text,
    is_trending boolean
)
language sql
stable
security definer
set search_path = ''
as $function$
    select
        p.id,
        p.user_id,
        coalesce(pr.username, 'anonymous')::text,
        p.content,
        p.post_type,
        p.location,
        p.score,
        p.comment_count,
        p.is_removed,
        p.created_at,
        coalesce(v.value, 0)::smallint as my_vote,
        e.event_start_at,
        e.event_end_at,
        p.image_path,
        (t.post_id is not null) as is_trending

    from public.posts p

    left join public.profiles pr
        on pr.id = p.user_id

    left join public.votes v
        on v.target_type = 'post'
        and v.target_id = p.id
        and v.user_id = auth.uid()

    left join public.events e
        on e.post_id = p.id

    left join public.trending_post_ids() t
        on t.post_id = p.id

    where p.id = p_post_id
        and auth.uid() is not null
        and not p.is_removed
        and not exists (
            select 1
            from public.user_blocks ub
            where ub.blocker_id = auth.uid()
                and ub.blocked_id = p.user_id
        );
$function$;

revoke all on function public.get_post(uuid)
    from public, anon, authenticated;

grant execute on function public.get_post(uuid)
    to authenticated;

notify pgrst, 'reload schema';
