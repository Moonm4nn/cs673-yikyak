-- Poll RPCs: create a poll, read a poll, vote on a poll

create function public.create_poll(
    p_question   text,
    p_options    text[],
    p_lat        double precision,
    p_lng        double precision,
    p_channel_id uuid default null
)
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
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
$$;

revoke all on function public.create_poll(text, text[], double precision, double precision, uuid)
    from public, anon, authenticated, service_role;
grant execute on function public.create_poll(text, text[], double precision, double precision, uuid)
    to authenticated;




create function public.get_poll(p_post_id uuid)
returns table (
    option_id     uuid,
    label         text,
    "position"    smallint,
    vote_count    integer,
    is_my_choice  boolean
)
language sql
stable
security definer
set search_path = ''
as $$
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
$$;

revoke all on function public.get_poll(uuid)
    from public, anon, authenticated, service_role;
grant execute on function public.get_poll(uuid)
    to authenticated;




create function public.cast_poll_vote(p_post_id uuid, p_option_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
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
$$;

revoke all on function public.cast_poll_vote(uuid, uuid)
    from public, anon, authenticated, service_role;
grant execute on function public.cast_poll_vote(uuid, uuid)
    to authenticated;
