package edu.cs673.yikyak_clone.data.model

enum class FeedSortMode(val apiValue: String, val label: String) {
    NEW("new", "New"),
    HOT("hot", "Hot"),
    TRENDING("trending", "Trending")
}