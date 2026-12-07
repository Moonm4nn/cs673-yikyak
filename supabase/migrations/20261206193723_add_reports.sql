create table if not exists public.reports (
    id uuid primary key default gen_random_uuid(),
    reporter_id uuid not null references auth.users(id) on delete cascade,
    target_type text not null check (target_type in ('post', 'comment')),
    target_id uuid not null,
    reason text not null,
    created_at timestamptz not null default now(),
    unique (reporter_id, target_type, target_id)
);

alter table public.reports enable row level security;

drop function if exists public.report_content(text, uuid, text);

create function public.report_content(
    p_target_type text,
    p_target_id uuid,
    p_reason text
)
returns void
language plpgsql
security definer
set search_path = public
as $function$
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

grant execute on function public.report_content(text, uuid, text) to authenticated;

notify pgrst, 'reload schema';
