package demo

fun beta(items: List<Int>): List<Int> {
    val kept = items.filter { it % 3 == 0 }
    val moved = kept.map { it + 7 }
    val sum = moved.sum()
    println("""beta sum $sum""")
    return moved.sortedDescending().take(5)
}

fun unrelated(path: String): Map<String, Int> {
    val counts = mutableMapOf<String, Int>()
    for (word in path.split('/')) {
        counts[word] = (counts[word] ?: 0) + 1
    }
    return counts.toSortedMap()
}
