SET local check_function_bodies = off;

CREATE OR REPLACE FUNCTION public.apply_comment_count()
  RETURNS TRIGGER
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
begin
  if tg_op = 'INSERT' then
    update posts set comment_count = comment_count + 1 where id = new.post_id;
  else
    update posts set comment_count = greatest(comment_count - 1, 0) where id = old.post_id;
  end if;
  return null;
end;
$function$;

CREATE OR REPLACE FUNCTION public.apply_vote_delta()
  RETURNS TRIGGER
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
declare
  v_threshold constant int := -3;
  v_delta int;
  v_type  text;
  v_id    uuid;
begin
  if tg_op = 'INSERT' then
    v_delta := new.value;  v_type := new.target_type;  v_id := new.target_id;
  elsif tg_op = 'UPDATE' then
    v_delta := new.value - old.value;  v_type := new.target_type;  v_id := new.target_id;
  else
    v_delta := -old.value;  v_type := old.target_type;  v_id := old.target_id;
  end if;

  if v_type = 'post' then
    update posts
       set score = score + v_delta,
           is_removed = is_removed or (score + v_delta <= v_threshold)
     where id = v_id;
  else
    update comments
       set score = score + v_delta,
           is_removed = is_removed or (score + v_delta <= v_threshold)
     where id = v_id;
  end if;
  return null;
end;
$function$;

CREATE OR REPLACE FUNCTION public.block_user (
  p_blocked_user_id uuid
)
  RETURNS void
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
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
$function$;

CREATE OR REPLACE FUNCTION public.cast_poll_vote (
  p_post_id   uuid,
  p_option_id uuid
)
  RETURNS void
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO ''
  AS $function$
begin
    if auth.uid() is null then
        raise exception 'not authenticated';
    end if;

    if not exists (
        select 1
        from public.poll_options o
        join public.posts p on p.id = o.post_id
        where o.id = p_option_id
          and o.post_id = p_post_id
          and not p.is_removed
    ) then
        raise exception 'option does not belong to this poll';
    end if;

    insert into public.poll_votes (post_id, option_id, user_id)
    values (p_post_id, p_option_id, auth.uid())
    on conflict (post_id, user_id)
    do update set option_id = excluded.option_id, created_at = now();
end;
$function$;

CREATE OR REPLACE FUNCTION public.create_comment (
  p_post_id   uuid,
  p_content   text,
  p_parent_id uuid DEFAULT NULL::uuid
)
  RETURNS uuid
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
declare
  v_id uuid;
begin
  if auth.uid() is null then
    raise exception 'not authenticated';
  end if;
  if exists (select 1 from profiles where id = auth.uid() and is_banned) then
    raise exception 'account banned';
  end if;
  if not exists (select 1 from posts where id = p_post_id and not is_removed) then
    raise exception 'post not found';
  end if;

  if p_parent_id is not null and not exists (
    select 1 from comments
    where id = p_parent_id
      and post_id = p_post_id
      and not is_removed
  ) then
    raise exception 'parent comment not found';
  end if;

  insert into comments (post_id, user_id, content, parent_id)
  values (p_post_id, auth.uid(), p_content, p_parent_id)
  returning id into v_id;

  return v_id;
end;
$function$;

CREATE OR REPLACE FUNCTION public.create_poll (
  p_question   text,
  p_options    text[],
  p_lat        double precision,
  p_lng        double precision,
  p_channel_id uuid             DEFAULT NULL::uuid
)
  RETURNS uuid
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO ''
  AS $function$
declare
    v_post_id uuid;
begin
    if coalesce(array_length(p_options, 1), 0) not between 2 and 4 then
        raise exception 'a poll needs 2 to 4 options';
    end if;

    if exists (
        select 1
        from unnest(p_options) as o(label)
        where o.label is null or btrim(o.label) = ''
    ) then
        raise exception 'poll options cannot be empty';
    end if;

    v_post_id := public.create_post(p_question, p_lat, p_lng, p_channel_id, 'poll');

    insert into public.poll_options (post_id, label, "position")
    select v_post_id, btrim(o.label), o.ord::smallint
    from unnest(p_options) with ordinality as o(label, ord);

    return v_post_id;
end;
$function$;

CREATE OR REPLACE FUNCTION public.create_post (
  p_content        text,
  p_lat            double precision,
  p_lng            double precision,
  p_channel_id     uuid                     DEFAULT NULL::uuid,
  p_post_type      text                     DEFAULT 'post'::text,
  p_event_start_at timestamp with time zone DEFAULT NULL::timestamp WITH time zone,
  p_event_end_at   timestamp with time zone DEFAULT NULL::timestamp WITH time zone,
  p_image_path     text                     DEFAULT NULL::text
)
  RETURNS uuid
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO ''
  AS $function$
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

CREATE OR REPLACE FUNCTION public.delete_my_account()
  RETURNS void
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO ''
  AS $function$
DECLARE
    v_user_id uuid := auth.uid();
BEGIN

    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    DELETE FROM auth.users
    WHERE id = v_user_id;

END;
$function$;

CREATE OR REPLACE FUNCTION public.ensure_my_profile()
  RETURNS void
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO ''
  AS $function$
DECLARE
    v_user_id uuid := auth.uid();
BEGIN

    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM auth.users
        WHERE id = v_user_id
    ) THEN
        RAISE EXCEPTION 'Auth user does not exist';
    END IF;

    INSERT INTO public.profiles (id)
    VALUES (v_user_id)
    ON CONFLICT (id) DO NOTHING;

END;
$function$;

CREATE OR REPLACE FUNCTION public.get_blocked_users()
  RETURNS TABLE (
    blocked_id uuid,
    username   text
  )
  LANGUAGE sql
  STABLE
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
    select
        ub.blocked_id,
        coalesce(pr.username, 'anonymous') as username
    from public.user_blocks ub
    left join public.profiles pr
           on pr.id = ub.blocked_id
    where ub.blocker_id = auth.uid()
    order by ub.created_at desc;
$function$;

CREATE OR REPLACE FUNCTION public.get_channels()
  RETURNS TABLE (
    id   uuid,
    name text
  )
  LANGUAGE sql
  STABLE
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
    select c.id, c.name
    from public.channels c
    order by c.name;
$function$;

CREATE OR REPLACE FUNCTION public.get_comments (
  p_post_id uuid
)
  RETURNS TABLE (
    id         uuid,
    parent_id  uuid,
    content    text,
    score      integer,
    created_at timestamp with time zone,
    my_vote    smallint,
    alias      text
  )
  LANGUAGE sql
  STABLE
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
  select c.id,
         c.parent_id,
         c.content,
         c.score,
         c.created_at,
         coalesce(v.value, 0)::smallint,
         case when c.user_id = p.user_id
              then 'OP'
              else coalesce(
                     pr.username,
                     'Anon-' || (abs(hashtext(c.user_id::text || c.post_id::text)::bigint) % 10000)::text
                   )
         end
  from comments c
  join posts p on p.id = c.post_id
  left join profiles pr on pr.id = c.user_id
  left join votes v
    on v.target_type = 'comment' and v.target_id = c.id and v.user_id = auth.uid()
  where c.post_id = p_post_id
    and not c.is_removed
    and not p.is_removed
  order by c.created_at;
$function$;

CREATE OR REPLACE FUNCTION public.get_my_notifications()
  RETURNS TABLE (
    id         uuid,
    post_id    uuid,
    comment_id uuid,
    type       text,
    is_read    boolean,
    created_at timestamp with time zone,
    content    text,
    alias      text
  )
  LANGUAGE sql
  STABLE
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
    select
        n.id,
        n.post_id,
        n.comment_id,
        n.type,
        n.is_read,
        n.created_at,
        c.content,
        case when c.user_id = p.user_id
            then 'OP'
            else 'Anon-' || (abs(hashtext(c.user_id::text || c.post_id::text)::bigint) % 10000)::text
        end as alias
    from notifications n
    join comments c on c.id = n.comment_id
    join posts p on p.id = n.post_id
    where n.recipient_id = auth.uid()
        and not c.is_removed
        and not p.is_removed
    order by n.created_at desc;
$function$;

CREATE OR REPLACE FUNCTION public.get_poll (
  p_post_id uuid
)
  RETURNS TABLE (
    option_id    uuid,
    label        text,
    "position"   smallint,
    vote_count   integer,
    is_my_choice boolean
  )
  LANGUAGE sql
  STABLE
  SECURITY DEFINER
  SET search_path TO ''
  AS $function$
    select
        o.id,
        o.label,
        o."position",
        count(v.user_id)::integer,
        coalesce(bool_or(v.user_id = auth.uid()), false)
    from public.poll_options o
    left join public.poll_votes v on v.option_id = o.id
    where o.post_id = p_post_id
    group by o.id
    order by o."position";
$function$;

CREATE OR REPLACE FUNCTION public.get_posts_within_radius (
  u_lat        double precision,
  u_lng        double precision,
  rad_km       double precision,
  p_channel_id uuid             DEFAULT NULL::uuid,
  page_offset  integer          DEFAULT 0,
  page_limit   integer          DEFAULT 20,
  sort_mode    text             DEFAULT 'new'::text
)
  RETURNS TABLE (
    id             uuid,
    user_id        uuid,
    username       text,
    content        text,
    post_type      text,
    location       extensions.geography,
    score          integer,
    comment_count  integer,
    is_removed     boolean,
    created_at     timestamp with time zone,
    my_vote        smallint,
    event_start_at timestamp with time zone,
    event_end_at   timestamp with time zone,
    image_path     text,
    is_trending    boolean
  )
  LANGUAGE sql
  STABLE
  SECURITY DEFINER
  SET search_path TO 'public', 'extensions'
  AS $function$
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

CREATE OR REPLACE FUNCTION public.get_user_posts (
  p_user_id uuid
)
  RETURNS TABLE (
    id             uuid,
    user_id        uuid,
    username       text,
    content        text,
    post_type      text,
    location       extensions.geography,
    score          integer,
    comment_count  integer,
    is_removed     boolean,
    created_at     timestamp with time zone,
    my_vote        smallint,
    event_start_at timestamp with time zone,
    event_end_at   timestamp with time zone,
    image_path     text
  )
  LANGUAGE sql
  STABLE
  SECURITY DEFINER
  SET search_path TO 'public', 'extensions'
  AS $function$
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

CREATE OR REPLACE FUNCTION public.handle_new_user()
  RETURNS TRIGGER
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO ''
  AS $function$
begin
  insert into public.profiles (id) values (new.id);
  return new;
end;
$function$;

CREATE OR REPLACE FUNCTION public.mark_notifications_read()
  RETURNS void
  LANGUAGE sql
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
    update notifications
    set is_read = true
    where recipient_id = auth.uid()
        and not is_read;
$function$;

CREATE OR REPLACE FUNCTION public.nearby_posts (
  p_lat      double precision,
  p_lng      double precision,
  p_radius_m double precision DEFAULT 8000,
  p_sort     text             DEFAULT 'new'::text,
  p_limit    integer          DEFAULT 30,
  p_offset   integer          DEFAULT 0
)
  RETURNS TABLE (
    id            uuid,
    content       text,
    score         integer,
    comment_count integer,
    created_at    timestamp with time zone,
    my_vote       smallint,
    distance_m    double precision
  )
  LANGUAGE sql
  STABLE
  SECURITY DEFINER
  SET search_path TO 'public', 'extensions'
  AS $function$
  select p.id,
         p.content,
         p.score,
         p.comment_count,
         p.created_at,
         coalesce(v.value, 0)::smallint,
         st_distance(p.location, st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography)
  from posts p
  left join votes v
    on v.target_type = 'post' and v.target_id = p.id and v.user_id = auth.uid()
  where not p.is_removed
    and st_dwithin(p.location, st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography, p_radius_m)
  order by
    case when p_sort = 'hot'
         then p.score / power(extract(epoch from (now() - p.created_at)) / 3600 + 2, 1.5)
    end desc nulls last,
    p.created_at desc
  limit least(p_limit, 100)
  offset p_offset;
$function$;

CREATE OR REPLACE FUNCTION public.notify_on_comment()
  RETURNS TRIGGER
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
declare
    v_recipient_id uuid;
begin
    if new.parent_id is null then
        select user_id into v_recipient_id
        from posts
        where id = new.post_id;

        if v_recipient_id <> new.user_id then
            insert into notifications (recipient_id, post_id, comment_id, type)
            values (v_recipient_id, new.post_id, new.id, 'post_reply');
        end if;
    else
        select user_id into v_recipient_id
        from comments
        where id = new.parent_id;

        if v_recipient_id <> new.user_id then
            insert into notifications (recipient_id, post_id, comment_id, type)
            values (v_recipient_id, new.post_id, new.id, 'comment_reply');
        end if;
    end if;
    return null;
end;
$function$;

CREATE OR REPLACE FUNCTION public.report_content (
  p_target_type text,
  p_target_id   uuid,
  p_reason      text
)
  RETURNS void
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
declare
    report_count integer;
begin
    insert into public.reports (reporter_id, target_type, target_id, reason)
    values (auth.uid(), p_target_type, p_target_id, p_reason)
    on conflict (reporter_id, target_type, target_id) do nothing;

    select count(*) into report_count
    from public.reports
    where target_type = p_target_type
      and target_id = p_target_id;

    if report_count >= 2 then
        if p_target_type = 'post' then
            update public.posts
            set is_removed = true
            where id = p_target_id;
        elsif p_target_type = 'comment' then
            update public.comments
            set is_removed = true
            where id = p_target_id;
        end if;
    end if;
end;
$function$;

CREATE OR REPLACE FUNCTION public.rls_auto_enable()
  RETURNS event_trigger
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO 'pg_catalog'
  AS $function$
DECLARE
  cmd record;
  tbl name;
BEGIN
  FOR cmd IN
    SELECT *
    FROM pg_event_trigger_ddl_commands()
    WHERE command_tag IN ('CREATE TABLE', 'CREATE TABLE AS', 'SELECT INTO')
      AND object_type IN ('table','partitioned table')
  LOOP
     IF cmd.schema_name IS NOT NULL AND cmd.schema_name IN ('public') AND cmd.schema_name NOT IN ('pg_catalog','information_schema') AND cmd.schema_name NOT LIKE 'pg_toast%' AND cmd.schema_name NOT LIKE 'pg_temp%' THEN
      BEGIN
        SELECT c.relname INTO tbl FROM pg_catalog.pg_class c WHERE c.oid = cmd.objid;
        EXECUTE format('alter table if exists %I.%I enable row level security', cmd.schema_name, tbl);
        RAISE LOG 'rls_auto_enable: enabled RLS on %', cmd.object_identity;
      EXCEPTION
        WHEN OTHERS THEN
          RAISE LOG 'rls_auto_enable: failed to enable RLS on %', cmd.object_identity;
      END;
     ELSE
        RAISE LOG 'rls_auto_enable: skip % (either system schema or not in enforced list: %.)', cmd.object_identity, cmd.schema_name;
     END IF;
  END LOOP;
END;
$function$;

CREATE OR REPLACE FUNCTION public.trending_post_ids (
  p_window    interval DEFAULT '03:00:00'::interval,
  p_threshold integer  DEFAULT 3
)
  RETURNS TABLE (
    post_id     uuid,
    trend_score integer
  )
  LANGUAGE sql
  STABLE
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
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

CREATE OR REPLACE FUNCTION public.unblock_user (
  p_blocked_user_id uuid
)
  RETURNS void
  LANGUAGE plpgsql
  SECURITY DEFINER
  SET search_path TO 'public'
  AS $function$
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
$function$;

REVOKE ALL ON TABLE "public"."posts" FROM "authenticated";

GRANT SELECT ON TABLE "public"."posts" TO "authenticated";

