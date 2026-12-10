-- ============================================================
-- 1. Harden content reporting
-- ============================================================

create or replace function public.report_content(
    p_target_type text,
    p_target_id uuid,
    p_reason text
)
returns void
language plpgsql
security definer
set search_path = ''
as $function$

declare
    v_reporter_id uuid := auth.uid();
    v_owner_id uuid;
    v_report_count integer;

begin

    -- Require a valid authenticated session.
    if v_reporter_id is null then
        raise exception 'Not authenticated';
    end if;

    -- Require an existing, non-banned profile.
    if not exists (
        select 1
        from public.profiles p
        where p.id = v_reporter_id
          and p.is_banned is false
    ) then
        raise exception 'Account unavailable or banned';
    end if;

    -- Only support post and comment reports.
    if p_target_type is null
        or p_target_type not in ('post', 'comment')
    then
        raise exception 'Invalid target type';
    end if;

    if p_target_id is null then
        raise exception 'Invalid target ID';
    end if;

    -- Match the existing ReportDialog options.
    if p_reason is null
        or p_reason not in (
            'Spam',
            'Harassment or Hate Speech',
            'Inappropriate Content',
            'Other'
        )
    then
        raise exception 'Invalid report reason';
    end if;

    -- Retrieve and lock the target.
    -- Locking serializes simultaneous reports of the same content.

    if p_target_type = 'post' then

        select p.user_id
        into v_owner_id
        from public.posts p
        where p.id = p_target_id
          and not p.is_removed
        for update;

    else

        select c.user_id
        into v_owner_id
        from public.comments c
        join public.posts p
            on p.id = c.post_id
        where c.id = p_target_id
          and not c.is_removed
          and not p.is_removed
        for update of c;

    end if;

    -- Reject missing or removed content.
    if v_owner_id is null then
        raise exception 'Content unavailable';
    end if;

    -- Prevent self-reporting.
    if v_owner_id = v_reporter_id then
        raise exception 'Cannot report your own content';
    end if;

    -- Record the report.
    -- The existing unique constraint prevents duplicate reports.
    insert into public.reports (
        reporter_id,
        target_type,
        target_id,
        reason
    )
    values (
        v_reporter_id,
        p_target_type,
        p_target_id,
        p_reason
    )
    on conflict (
        reporter_id,
        target_type,
        target_id
    ) do nothing;

    -- Count distinct reporting accounts.
    select count(distinct reporter_id)
    into v_report_count
    from public.reports
    where target_type = p_target_type
      and target_id = p_target_id
      and reporter_id <> v_owner_id;

    -- Remove content after two distinct reports.
    if v_report_count >= 2 then

        if p_target_type = 'post' then

            update public.posts
            set is_removed = true
            where id = p_target_id;

        else

            update public.comments
            set is_removed = true
            where id = p_target_id;

        end if;

    end if;

end;

$function$;


-- ============================================================
-- 2. Update comment retrieval
-- ============================================================
--
-- DROP is required because the return structure is changing.

drop function if exists public.get_comments(uuid);

create function public.get_comments(
    p_post_id uuid
)
returns table (
    id uuid,
    parent_id uuid,
    content text,
    score integer,
    created_at timestamptz,
    my_vote smallint,
    alias text,
    is_mine boolean
)
language sql
stable
security definer
set search_path = ''
as $function$

    with visible_comments as (

        select
            c.id,
            c.parent_id,
            c.content,
            c.score,
            c.created_at,

            coalesce(v.value, 0)::smallint as my_vote,

            case
                when c.user_id = p.user_id
                    then 'OP'

                else coalesce(
                    pr.username,
                    'Anon-' ||
                    (
                        abs(
                            hashtext(
                                c.user_id::text ||
                                c.post_id::text
                            )::bigint
                        ) % 10000
                    )::text
                )
            end as alias,

            (c.user_id = auth.uid()) as is_mine

        from public.comments c

        join public.posts p
            on p.id = c.post_id

        left join public.profiles pr
            on pr.id = c.user_id

        left join public.votes v
            on v.target_type = 'comment'
            and v.target_id = c.id
            and v.user_id = auth.uid()

        where c.post_id = p_post_id

            -- Require authentication.
            and auth.uid() is not null

            -- Exclude removed content.
            and not c.is_removed
            and not p.is_removed

            -- Exclude comments from blocked users.
            and not exists (
                select 1
                from public.user_blocks ub
                where ub.blocker_id = auth.uid()
                  and ub.blocked_id = c.user_id
            )

            -- Exclude discussion on a blocked user's post.
            and not exists (
                select 1
                from public.user_blocks ub
                where ub.blocker_id = auth.uid()
                  and ub.blocked_id = p.user_id
            )
    )

    select
        vc.id,

        -- Promote visible replies to top-level comments
        -- if their original parent is no longer visible.
        case
            when parent.id is not null
                then vc.parent_id
            else null::uuid
        end as parent_id,

        vc.content,
        vc.score,
        vc.created_at,
        vc.my_vote,
        vc.alias,
        vc.is_mine

    from visible_comments vc

    left join visible_comments parent
        on parent.id = vc.parent_id

    order by
        vc.created_at,
        vc.id;

$function$;


-- ============================================================
-- 3. Restore execution permissions
-- ============================================================

revoke all on function
    public.report_content(text, uuid, text)
from public, anon, authenticated;

grant execute on function
    public.report_content(text, uuid, text)
to authenticated;


revoke all on function
    public.get_comments(uuid)
from public, anon, authenticated;

grant execute on function
    public.get_comments(uuid)
to authenticated;


-- ============================================================
-- 4. Refresh PostgREST schema cache
-- ============================================================

notify pgrst, 'reload schema';