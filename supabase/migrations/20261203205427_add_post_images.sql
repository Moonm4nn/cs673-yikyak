--Updating posts table with image_path column
alter table public.posts
  add column image_path text
  check (image_path is null or image_path ~ '^[0-9a-f-]{36}[.]jpg$');

--Updating create post for adding images
drop function if exists public.create_post(text, double precision, double precision, uuid, text, timestamptz, timestamptz);

create function public.create_post (
  p_content    text,
  p_lat        double precision,
  p_lng        double precision,
  p_channel_id uuid default null,
  p_post_type  text default 'post',
  p_event_start_at  timestamptz default null,
  p_event_end_at    timestamptz default null,
  p_image_path text default null
)
  returns uuid
  language plpgsql
  security definer
  set search_path to ''
as $function$
declare
    v_id uuid;
begin
    if auth.uid() is null then
        raise exception 'not authenticated';
    end if;

    if exists (
        select 1
        from public.profiles
        where id = auth.uid()
          and is_banned is true
    ) then
        raise exception 'account banned';
    end if;

    if p_content is null or btrim(p_content) = '' then
        raise exception 'post content cannot be empty';
    end if;

    if p_lat is null or p_lat < -90 or p_lat > 90 then
        raise exception 'invalid latitude';
    end if;

    if p_lng is null or p_lng < -180 or p_lng > 180 then
        raise exception 'invalid longitude';
    end if;

    if p_channel_id is not null
       and not exists (select 1 from public.channels where id = p_channel_id) then
        raise exception 'channel does not exist';
    end if;

    if p_post_type = 'event' then
        if p_event_start_at is null or p_event_end_at is null then
            raise exception 'event start and end times are required';
        end if;

        if p_event_end_at <= p_event_start_at then
            raise exception 'event end time must be after start time';
        end if;
    end if;

    if p_image_path is not null and p_image_path !~ '^[0-9a-f-]{36}[.]jpg$' then
        raise exception 'invalid image path';
    end if;

    insert into public.posts (user_id, content, location, channel_id, post_type, image_path)
    values (
        auth.uid(),
        p_content,
        extensions.st_setsrid(
            extensions.st_makepoint(p_lng, p_lat),
            4326
        )::extensions.geography,
        p_channel_id,
        p_post_type,
        p_image_path
    )
    returning id into v_id;

    if p_post_type = 'event' then
        insert into public.events (post_id, event_start_at, event_end_at)
        values (
            v_id,
            p_event_start_at,
            p_event_end_at
        );
    end if;

    return v_id;
end;
$function$;

revoke execute on function public.create_post(text, double precision, double precision, uuid, text, timestamptz, timestamptz, text)
  from public, anon;
grant execute on function public.create_post(text, double precision, double precision, uuid, text, timestamptz, timestamptz, text)
  to authenticated;


--Updating for returning image paths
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
    left join public.votes v
           on v.target_type = 'post'
          and v.target_id = p.id
          and v.user_id = auth.uid()
    left join public.events e
          on e.post_id = p.id
    where not p.is_removed
      and (p.channel_id is not distinct from p_channel_id)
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