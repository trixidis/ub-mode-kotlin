package demo

/* The same shape as Even.beta: only locals, literals and predicates differ. */
fun alpha(xs: List<Int>): List<Int> {
    val ys = xs.filter { it % 2 == 1 }   // odd
    val zs = ys.map { it + 1 }
    val total = zs.sum()
    println("alpha total $total")
    return zs.sortedDescending().take(3)
}

fun tiny(a: Int) = a + 1

class Garage(private val bikes: MutableList<String>) {
    fun park(name: String): Boolean {
        if (name.isBlank()) return false
        if (bikes.contains(name)) return false
        bikes.add(name)
        return true
    }
}
