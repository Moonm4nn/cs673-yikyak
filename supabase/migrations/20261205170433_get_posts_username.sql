drop function if exists public.get_posts_within_radius(
    double precision, double precision, double precision, uuid, integer, integer, boolean
);

create function public.get_posts_within_radius(
    u_lat double precision,
    u_lng double precision,
    rad_km double precision,
    p_channel_id uuid default null,
    page_offset integer default 0,
    page_limit integer default 20,
    sort_by_hot boolean default false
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
    image_path text
)
language sql
stable
security definer
set search_path = public, extensions
as $function$
    select
        p.id,
        p.user_id,
        pr.username,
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
        p.image_path
    from public.posts p
    left join public.profiles pr
           on pr.id = p.user_id
    left join public.votes v
           on v.target_type = 'post'
          and v.target_id = p.id
          and v.user_id = auth.uid()
    left join public.events e
          on e.post_id = p.id
    where not p.is_removed
        and (p.channel_id is not distinct from p_channel_id)
        and not exists (
            select 1
            from public.user_blocks ub
            where ub.blocker_id = auth.uid()
                and ub.blocked_id = p.user_id
        )
        and st_dwithin(
            p.location,
            st_setsrid(st_makepoint(u_lng, u_lat), 4326)::geography,
            rad_km * 1000.0
            )
    order by
        case when sort_by_hot then coalesce(p.score, 0) + coalesce(p.comment_count, 0) end desc nulls last,
        case when not sort_by_hot then p.created_at end desc nulls last,
        p.created_at desc
    limit page_limit
    offset page_offset;
$function$;

revoke execute on function public.get_posts_within_radius(
    double precision, double precision, double precision, uuid, integer, integer, boolean
) from public, anon;

grant execute on function public.get_posts_within_radius(
    double precision, double precision, double precision, uuid, integer, integer, boolean
) to authenticated;

drop function if exists public.get_user_posts(uuid);

create function public.get_user_posts(
    p_user_id uuid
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
    image_path text
)
language sql
stable
security definer
set search_path = public, extensions
as $function$
    select
        p.id,
        p.user_id,
        pr.username,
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
        p.image_path
    from public.posts p
    left join public.profiles pr
           on pr.id = p.user_id
    left join public.votes v
           on v.target_type = 'post'
          and v.target_id = p.id
          and v.user_id = auth.uid()
    left join public.events e
          on e.post_id = p.id
    where p.user_id = p_user_id
      and not p.is_removed
    order by p.created_at desc;
$function$;

revoke execute on function public.get_user_posts(uuid) from public, anon;

grant execute on function public.get_user_posts(uuid) to authenticated;

drop function if exists public.get_blocked_users();

create function public.get_blocked_users()
returns table (
    blocked_id uuid,
    username text
)
language sql
stable
security definer
set search_path = public
as $function$
    select
        ub.blocked_id,
        coalesce(pr.username, 'anonymous') as username
    from public.user_blocks ub
    left join public.profiles pr
           on pr.id = ub.blocked_id
    where ub.blocker_id = auth.uid()
    order by ub.created_at desc;
$function$;

revoke execute on function public.get_blocked_users() from public, anon;
grant execute on function public.get_blocked_users() to authenticated;

notify pgrst, 'reload schema';