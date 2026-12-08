package edu.cs673.yikyak_clone.data

import edu.cs673.yikyak_clone.BuildConfig

fun postImageUrl(path: String): String =
    "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/post-images/$path"

fun avatarImageUrl(path: String): String =
    "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/avatars/$path"