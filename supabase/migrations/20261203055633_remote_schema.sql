SET local check_function_bodies = off;

CREATE TABLE "public"."events" (
  "post_id"        uuid                     NOT NULL,
  "event_start_at" timestamp with time zone NOT NULL,
  "event_end_at"   timestamp with time zone NOT NULL,
  CONSTRAINT "events_pkey" PRIMARY KEY (post_id),
  CONSTRAINT "events_valid_dates_check" CHECK ((event_end_at > event_start_at))
);

ALTER TABLE "public"."events"
  ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE "public"."events" FROM "anon", "authenticated";

ALTER TABLE "public"."posts"
  ADD COLUMN "post_type" text NOT NULL DEFAULT 'post'::text;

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

CREATE OR REPLACE FUNCTION public.create_post (
  p_content    text,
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

    insert into public.posts (user_id, content, location, channel_id)
    values (
        auth.uid(),
        p_content,
        extensions.st_setsrid(
            extensions.st_makepoint(p_lng, p_lat),
            4326
        )::extensions.geography,
        p_channel_id
    )
    returning id into v_id;

    return v_id;
end;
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
              else 'Anon-' || (abs(hashtext(c.user_id::text || c.post_id::text)::bigint) % 10000)::text
         end
  from comments c
  join posts p on p.id = c.post_id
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

CREATE OR REPLACE FUNCTION public.get_posts_within_radius (
  u_lat        double precision,
  u_lng        double precision,
  rad_km       double precision,
  p_channel_id uuid             DEFAULT NULL::uuid,
  page_offset  integer          DEFAULT 0,
  page_limit   integer          DEFAULT 20,
  sort_by_hot  boolean          DEFAULT false
)
  RETURNS TABLE (
    id            uuid,
    user_id       uuid,
    content       text,
    location      extensions.geography,
    score         integer,
    comment_count integer,
    is_removed    boolean,
    created_at    timestamp with time zone,
    my_vote       smallint
  )
  LANGUAGE sql
  STABLE
  SECURITY DEFINER
  SET search_path TO 'public', 'extensions'
  AS $function$
    select
        p.id,
        p.user_id,
        p.content,
        p.location,
        p.score,
        p.comment_count,
        p.is_removed,
        p.created_at,
        coalesce(v.value, 0)::smallint as my_vote
    from public.posts p
    left join public.votes v
           on v.target_type = 'post'
          and v.target_id = p.id
          and v.user_id = auth.uid()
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

ALTER TABLE "public"."events"
  ADD CONSTRAINT "events_post_id_fkey" FOREIGN KEY (post_id) REFERENCES public.posts(id) ON DELETE CASCADE;

ALTER TABLE "public"."posts"
  ADD CONSTRAINT "posts_post_type_check" CHECK ((post_type = ANY (ARRAY['post'::text, 'event'::text])));

REVOKE ALL ON TABLE "public"."events" FROM "postgres";

GRANT DELETE, INSERT, MAINTAIN, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE ON TABLE "public"."events" TO "postgres";

REVOKE ALL ON TABLE "public"."events" FROM "service_role";

GRANT MAINTAIN, REFERENCES, TRIGGER, TRUNCATE ON TABLE "public"."events" TO "service_role";

REVOKE ALL ON TABLE "public"."posts" FROM "authenticated";

GRANT SELECT ON TABLE "public"."posts" TO "authenticated";

