package az.qoshul.app

// Loop 80 — suppress ad probe: CI logunda hansı @Suppress işlədiyini
// görəcəyik. Hər funksiya ayrı suppress adı ilə eyni warning patterni daşıyır.

@Suppress("UNUSED_VALUE")
fun probeUnusedValue() {
    runCatching { println("a") }
}

@Suppress("UnusedReturnValue")
fun probeUnusedReturnValue() {
    runCatching { println("b") }
}

@Suppress("UnusedResult")
fun probeUnusedResult() {
    runCatching { println("c") }
}

@Suppress("UnusedExpression")
fun probeUnusedExpression() {
    runCatching { println("d") }
}
