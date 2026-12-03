CREATE OR REPLACE FUNCTION public.delete_my_account()
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
    v_user_id uuid := auth.uid();
BEGIN

    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    DELETE FROM auth.users
    WHERE id = v_user_id;

END;
$$;

REVOKE ALL ON FUNCTION public.delete_my_account()
FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.delete_my_account()
TO authenticated;