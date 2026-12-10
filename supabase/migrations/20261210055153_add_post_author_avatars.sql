-- ============================================================
-- 1. Remove existing functions
-- ============================================================
-- Required because the return table structures are changing.

drop function if exists public.get_posts_within_radius(
    double precision,
    double precision,
    double precision,
    uuid,
    integer,
    integer,
    text
);

drop function if exists public.get_post(uuid);

drop function if exists public.get_user_posts(uuid);


-- ============================================================
-- 2. Retrieve posts within the user's geographic feed
-- ============================================================

create function public.get_posts_within_radius(
    u_lat double precision,
    u_lng double precision,
    rad_km double precision,
    p_channel_id uuid default null,
    page_offset integer default 0,
    page_limit integer default 20,
    sort_mode text default 'new'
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
    is_trending boolean,
    avatar_path text
)
language sql
stable
security definer
set search_path = 'public', 'extensions'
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
        (t.post_id is not null) as is_trending,
        pr.avatar_path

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

    where not p.is_removed

        -- Require an authenticated session.
        and auth.uid() is not null

        -- Exclude expired campus events.
        and (
            p.post_type <> 'event'
            or e.event_end_at > now()
        )

        -- Retrieve posts belonging to the selected channel.
        and (
            p.channel_id is not distinct from p_channel_id
        )

        -- Exclude posts from blocked users.
        and not exists (
            select 1
            from public.user_blocks ub
            where ub.blocker_id = auth.uid()
                and ub.blocked_id = p.user_id
        )

        -- Apply trending filter when selected.
        and (
            sort_mode <> 'trending'
            or t.post_id is not null
        )

        -- Geographic radius filtering.
        and st_dwithin(
            p.location,
            st_setsrid(
                st_makepoint(u_lng, u_lat),
                4326
            )::geography,
            rad_km * 1000.0
        )

    order by

        case
            when sort_mode = 'trending'
            then t.trend_score
        end desc nulls last,

        case
            when sort_mode = 'hot'
            then coalesce(p.score, 0)
                + coalesce(p.comment_count, 0)
        end desc nulls last,

        p.created_at desc,

        -- Deterministic tie-breaker for pagination.
        p.id desc

    limit page_limit
    offset page_offset;

$function$;


-- ============================================================
-- 3. Retrieve an individual post
-- ============================================================

create function public.get_post(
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
    is_trending boolean,
    avatar_path text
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
        (t.post_id is not null) as is_trending,
        pr.avatar_path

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

        -- Prevent retrieval of blocked users' posts.
        and not exists (
            select 1
            from public.user_blocks ub
            where ub.blocker_id = auth.uid()
                and ub.blocked_id = p.user_id
        );

$function$;


-- ============================================================
-- 4. Retrieve posts belonging to the current user's profile
-- ============================================================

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
    image_path text,
    avatar_path text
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
        pr.avatar_path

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

        -- Users may retrieve their own post history.
        and p_user_id = auth.uid()

        and not p.is_removed

    order by
        p.created_at desc,
        p.id desc;

$function$;


-- ============================================================
-- 5. Restore authenticated RPC execution permissions
-- ============================================================

revoke all on function public.get_posts_within_radius(
    double precision,
    double precision,
    double precision,
    uuid,
    integer,
    integer,
    text
)
from public, anon, authenticated;

grant execute on function public.get_posts_within_radius(
    double precision,
    double precision,
    double precision,
    uuid,
    integer,
    integer,
    text
)
to authenticated;


revoke all on function public.get_post(uuid)
from public, anon, authenticated;

grant execute on function public.get_post(uuid)
to authenticated;


revoke all on function public.get_user_posts(uuid)
from public, anon, authenticated;

grant execute on function public.get_user_posts(uuid)
to authenticated;

notify pgrst, 'reload schema';