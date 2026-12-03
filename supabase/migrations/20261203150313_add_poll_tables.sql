-- Creates poll tables and allows 'poll' as a post type

alter table public.posts
    drop constraint posts_post_type_check,
    add constraint posts_post_type_check
        check (post_type in ('post', 'event', 'poll'));

create table public.poll_options (
    id          uuid primary key default gen_random_uuid(),
    post_id     uuid not null references public.posts(id) on delete cascade,
    label       text not null,
    "position"  smallint not null
);

create index poll_options_post_id_idx on public.poll_options (post_id);

create table public.poll_votes (
    post_id     uuid not null references public.posts(id) on delete cascade,
    option_id   uuid not null references public.poll_options(id) on delete cascade,
    user_id     uuid not null references public.profiles(id) on delete cascade,
    created_at  timestamptz not null default now(),
    primary key (post_id, user_id)
);

revoke all privileges on table public.poll_options from public, anon, authenticated;
revoke all privileges on table public.poll_votes from public, anon, authenticated;