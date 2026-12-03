CREATE OR REPLACE FUNCTION public.ensure_my_profile()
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
$$;

REVOKE ALL ON FUNCTION public.ensure_my_profile()
FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.ensure_my_profile()
TO authenticated;