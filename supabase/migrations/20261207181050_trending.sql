-- new function to get trending posts
create function public.trending_post_ids(
    p_window    interval default interval '3 hours',
    p_threshold int      default 3
)
returns table (post_id uuid, trend_score int)
language sql
stable
security definer
set search_path = public
as $function$
    select p.id,
           (coalesce(v.ups, 0) + 2 * coalesce(c.commenters, 0))::int as trend_score
    from public.posts p
    left join (
        select target_id, count(*) as ups
        from public.votes
        where target_type = 'post' and value = 1
          and created_at > now() - p_window
        group by target_id
    ) v on v.target_id = p.id
    left join (
        select post_id, count(distinct user_id) as commenters
        from public.comments
        where not is_removed
          and created_at > now() - p_window
        group by post_id
    ) c on c.post_id = p.id
    where not p.is_removed
      and coalesce(v.ups, 0) + 2 * coalesce(c.commenters, 0) >= p_threshold;
$function$;

revoke execute on function public.trending_post_ids(interval, int)
  from public, anon, authenticated;


--Updated get_posts_within_radius to add trending as a filter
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
    is_trending boolean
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
    where not p.is_removed
      and (p.channel_id is not distinct from p_channel_id)
      and not exists (
          select 1
          from public.user_blocks ub
          where ub.blocker_id = auth.uid()
              and ub.blocked_id = p.user_id
      )
      and (sort_mode <> 'trending' or t.post_id is not null)
      and st_dwithin(
            p.location,
            st_setsrid(st_makepoint(u_lng, u_lat), 4326)::geography,
            rad_km * 1000.0
          )
    order by
        case when sort_mode = 'trending' then t.trend_score end desc nulls last,
        case when sort_mode = 'hot' then coalesce(p.score, 0) + coalesce(p.comment_count, 0) end desc nulls last,
        p.created_at desc
    limit page_limit
    offset page_offset;
$function$;

revoke execute on function public.get_posts_within_radius(
    double precision, double precision, double precision, uuid, integer, integer, text
) from public, anon;

grant execute on function public.get_posts_within_radius(
    double precision, double precision, double precision, uuid, integer, integer, text
) to authenticated;
