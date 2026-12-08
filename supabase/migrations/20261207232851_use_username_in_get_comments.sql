-- changes get_comments to use username as alias if available
create or replace function public.get_comments (
  p_post_id uuid
)
  returns table (
    id         uuid,
    parent_id  uuid,
    content    text,
    score      integer,
    created_at timestamp with time zone,
    my_vote    smallint,
    alias      text
  )
  language sql
  stable
  security definer
  set search_path to 'public'
as $function$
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