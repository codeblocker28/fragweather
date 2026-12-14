package com.fragweather.app.scoring

import com.fragweather.app.data.WardrobeItem

/** Which Layering Lab slot the picker is currently choosing for. */
enum class LayerSlot { BASE, TOP }

/**
 * Immutable Layering Lab picker state. All picker transitions are pure so the
 * reset rules are unit-testable without Compose or a ViewModel:
 *
 * - [openPicker] (tapping Choose/Change scent, or switching Base <-> Topper
 *   pickers) always clears the search [query].
 * - [select] (picking a scent for a slot) closes the picker and clears the
 *   search query, so the next slot opens with an empty box.
 * - [clear] (slot Clear button) clears that slot and the search query.
 * - [resetOnExit] (leaving the Lab) returns a completely fresh state: empty
 *   base, empty topper, no picker, empty query. A prefilled base supplied
 *   via the constructor (Detail "Layer with this bottle") survives entry —
 *   only an explicit exit reset clears it.
 */
data class LayeringLabUiState(
    val base: LayeringScent? = null,
    val top: LayeringScent? = null,
    val choosing: LayerSlot? = null,
    val query: String = ""
) {
    fun openPicker(slot: LayerSlot): LayeringLabUiState =
        copy(choosing = slot, query = "")

    fun select(slot: LayerSlot, scent: LayeringScent): LayeringLabUiState = copy(
        base = if (slot == LayerSlot.BASE) scent else base,
        top = if (slot == LayerSlot.TOP) scent else top,
        choosing = null,
        query = ""
    )

    fun clear(slot: LayerSlot): LayeringLabUiState = copy(
        base = if (slot == LayerSlot.BASE) null else base,
        top = if (slot == LayerSlot.TOP) null else top,
        query = ""
    )

    fun withQuery(text: String): LayeringLabUiState = copy(query = text)

    fun clearQuery(): LayeringLabUiState = copy(query = "")

    fun closePicker(): LayeringLabUiState = copy(choosing = null)

    fun swap(): LayeringLabUiState = copy(base = top, top = base)

    fun resetOnExit(): LayeringLabUiState = LayeringLabUiState()
}

/**
 * Wardrobe picker list: every bottle (no cap), filtered live against the
 * search [query] by name, brand, or notes (custom accords), case-insensitive
 * — every whitespace token in the query must appear in the haystack. The
 * already-selected opposite slot's bottle ([exclude]) is hidden so a pair
 * never layers a bottle over itself. Blank query shows the full wardrobe.
 */
fun filterLayeringWardrobe(
    items: List<WardrobeItem>,
    query: String,
    exclude: LayeringScent?
): List<WardrobeItem> {
    // Bounded like the catalogue sanitizer (≤8 tokens × ≤64 chars): the query
    // is re-evaluated per keystroke over the whole wardrobe, so an unbounded
    // pasted query must not multiply into unbounded per-row substring scans.
    val tokens = query.lowercase().split(Regex("\\s+"))
        .map { it.take(64) }
        .filter { it.isNotBlank() }
        .take(8)
    return items.filter { item ->
        if (exclude != null && isSameBottle(item, exclude)) {
            return@filter false
        }
        if (tokens.isEmpty()) {
            return@filter true
        }
        val haystack = (item.name + " " + item.brand + " " + item.customAccords).lowercase()
        tokens.all { it in haystack }
    }
}

private fun isSameBottle(item: WardrobeItem, scent: LayeringScent): Boolean {
    val perfume = scent.perfume
    return if (item.perfumeId > 0) {
        perfume.id == item.perfumeId
    } else {
        perfume.id == 0L &&
            item.name.equals(perfume.name, ignoreCase = true) &&
            item.brand.equals(perfume.brand, ignoreCase = true)
    }
}
