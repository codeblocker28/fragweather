package com.fragweather.app.scoring

import android.content.Context
import androidx.annotation.Keep
import com.fragweather.app.data.ConcentrationFamily
import com.fragweather.app.data.Perfume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import kotlin.math.roundToInt

/** One curated community bottle entry from community_calibration.json. */
@Keep
data class CommunityBottle(
    val name: String,
    val brand: String,
    val tags: List<String>,
    val heatMod: Int,
    val humidityMod: Int,
    val coldMod: Int,
    val note: String
)

/** One curated pairing: exact bottles and/or accord archetypes. */
@Keep
data class CommunityCombo(
    val baseName: String,
    val baseBrand: String,
    val topperName: String,
    val topperBrand: String,
    val baseArchetype: String,
    val topperArchetype: String,
    val synergyBoost: Int,
    val order: String,
    val insight: String
)

/**
 * Offline community calibration (assets/community_calibration.json): 233
 * curated bottles with bounded climate modifiers and 253 proven pairings.
 * Loaded once on IO, SHA-256-verified, fail-safe to "no calibration" on any
 * mismatch. All matching is by normalized brand+name (concentration suffixes
 * stripped, initials aliases resolved) with archetype fallback for combos.
 */
@Keep
class CommunityCalibration internal constructor(
    val bottles: List<CommunityBottle>,
    val combos: List<CommunityCombo>
) {
    private val bottleIndex: Map<String, CommunityBottle> = buildMap {
        bottles.forEach { bottle ->
            bottleKeys(bottle.brand, bottle.name).forEach { key ->
                if (!containsKey(key)) put(key, bottle)
            }
        }
    }

    private val comboBaseTokens: List<Set<String>> = combos.map { archetypeTokens(it.baseArchetype) }
    private val comboTopTokens: List<Set<String>> = combos.map { archetypeTokens(it.topperArchetype) }
    private val archetypeVocab: Set<String> = buildSet {
        combos.forEach { addAll(archetypeTokens(it.baseArchetype)); addAll(archetypeTokens(it.topperArchetype)) }
    }

    /** Matching curated bottle for [perfume], if any. */
    fun bottleFor(perfume: Perfume): CommunityBottle? {
        for (key in perfumeKeys(perfume.brand, perfume.name)) {
            bottleIndex[key]?.let { return it }
        }
        return null
    }

    /**
     * Short Detail/Lab badge, e.g. "Community: Beast Mode".
     *
     * Priority: season-dominant archetype > curated tag (season-guarded) >
     * Office Safe / All-Season synth. Never blank when votes suffice.
     *
     * Regression guard (High Heat King bug): a curated season tag may never
     * contradict the catalogue season votes shown in the same UI ("Community
     * votes peak in winter for this one"). Heavy winter bottles (A*Men,
     * Spicebomb, Liquid Brun) therefore degrade to winter badges, and High
     * Heat King requires summer to dominate winter AND fall (share >= 0.40)
     * without heavy accords dominating. Mirrors the web classifier exactly.
     */
    fun badgeFor(perfume: Perfume): String? {
        val curated = bottleFor(perfume)?.tags?.firstOrNull()
        val tag = seasonBadgeTag(perfume)
            ?: if (curated != null) correctSeasonTag(curated, perfume) else versatileBadgeTag(perfume)
        if (tag.isNullOrBlank()) return null
        val pretty = if (tag == "all_season_staple") {
            "All-Season Staple"
        } else {
            tag.split('_')
                .filter { it.isNotBlank() }
                .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
        }
        return if (pretty.isBlank()) null else "Community: $pretty"
    }

    /**
     * Bounded climate modifier for today's air: heat (>=27C -> heat_mod),
     * cold (<=10C -> cold_mod), plus half the humidity_mod when humid
     * (>=75%), clamped to [-12, 12].
     */
    fun climateModifierFor(perfume: Perfume, realFeelC: Double, humidityPercent: Int): Int {
        val bottle = bottleFor(perfume) ?: return 0
        val climate = when {
            realFeelC >= 27.0 -> bottle.heatMod
            realFeelC <= 10.0 -> bottle.coldMod
            else -> 0
        }
        val humid = if (humidityPercent >= 75) bottle.humidityMod / 2 else 0
        return (climate + humid).coerceIn(-12, 12)
    }

    /**
     * Best curated combo for a (base, topper) pair: exact bottle pair first
     * (either orientation), else the archetype-overlap winner. Null if none.
     */
    fun comboFor(base: Perfume, top: Perfume): CommunityCombo? {
        val baseKeys = perfumeKeys(base.brand, base.name)
        val topKeys = perfumeKeys(top.brand, top.name)

        combos.forEachIndexed { index, combo ->
            val comboBaseKeys = bottleKeys(combo.baseBrand, combo.baseName)
            val comboTopKeys = bottleKeys(combo.topperBrand, combo.topperName)
            val ordered = baseKeys.any { it in comboBaseKeys } && topKeys.any { it in comboTopKeys }
            val swapped = baseKeys.any { it in comboTopKeys } && topKeys.any { it in comboBaseKeys }
            if (ordered || swapped) return combo
        }

        val baseTokens = scentTokens(base)
        val topTokens = scentTokens(top)
        var best: CommunityCombo? = null
        var bestScore = -1
        combos.forEachIndexed { index, combo ->
            val orderedBase = (baseTokens intersect comboBaseTokens[index]).size
            val orderedTop = (topTokens intersect comboTopTokens[index]).size
            val swappedBase = (baseTokens intersect comboTopTokens[index]).size
            val swappedTop = (topTokens intersect comboBaseTokens[index]).size
            val orderedOk = archetypeSideOk(orderedBase, comboBaseTokens[index].size) &&
                archetypeSideOk(orderedTop, comboTopTokens[index].size)
            val swappedOk = archetypeSideOk(swappedBase, comboTopTokens[index].size) &&
                archetypeSideOk(swappedTop, comboBaseTokens[index].size)
            val score = maxOf(
                if (orderedOk) orderedBase + orderedTop else -1,
                if (swappedOk) swappedBase + swappedTop else -1
            )
            if (score > bestScore) {
                bestScore = score
                best = combo
            }
        }
        return if (bestScore >= 0) best else null
    }

    private fun archetypeSideOk(overlap: Int, sideSize: Int): Boolean =
        overlap >= minOf(2, sideSize)

    private fun scentTokens(perfume: Perfume): Set<String> {
        val out = mutableSetOf<String>()
        (perfume.accords + perfume.notesTop + perfume.notesMiddle + perfume.notesBase)
            .forEach { term ->
                term.name.lowercase().split(Regex("[^a-z0-9]+")).forEach { word ->
                    when {
                        word == "ambergris" -> out += "amber"
                        word in archetypeVocab -> out += word
                        word in CATEGORY_TOKENS -> out += word
                    }
                }
            }
        return out
    }

    companion object {
        private val CATEGORY_TOKENS = setOf(
            "fresh", "smoky", "woody", "sweet", "amber", "oud", "citrus",
            "floral", "musk", "spicy", "leather", "aquatic", "vanilla"
        )

        /** Normalized identity keys for a (brand, name) pair, incl. initials aliases. */
        internal fun bottleKeys(brand: String, name: String): Set<String> {
            val brandKey = normalizeBrand(brand)
            val canonical = canonicalName(name)
            val keys = mutableSetOf<String>()
            if (brandKey.isNotBlank()) keys += "$brandKey|$canonical"
            keys += canonical
            val initials = initialsOf(canonical)
            if (initials.isNotBlank() && initials != canonical) {
                if (brandKey.isNotBlank()) keys += "$brandKey|$initials"
                keys += initials
            }
            return keys
        }

        internal fun perfumeKeys(brand: String, name: String): Set<String> =
            bottleKeys(brand, name)

        internal fun archetypeTokens(archetype: String): Set<String> =
            archetype.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.toSet()

        private fun normalizeBrand(brand: String): String =
            brand.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim().replace(Regex("\\s+"), " ")

        private fun canonicalName(name: String): String {
            // ConcentrationFamily.baseKey strips EDP/EDT/Parfum/... suffixes.
            val base = ConcentrationFamily.baseKey(name.trim())
            return ALIAS_NAMES[base] ?: base
        }

        /** "club de nuit intense man" -> "cdnim"; "baccarat rouge 540" -> "br540". */
        private fun initialsOf(canonicalName: String): String {
            val words = canonicalName.split(" ").filter { it.isNotBlank() }
            if (words.isEmpty()) return ""
            val numericTail = words.lastOrNull()?.all { it.isDigit() } == true
            val letters = words.dropLast(if (numericTail) 1 else 0)
                .joinToString("") { it.firstOrNull()?.toString() ?: "" }
            return if (numericTail) letters + words.last() else letters
        }

        private val ALIAS_NAMES = mapOf(
            "cdnim" to "club de nuit intense man",
            "club de nuit intense" to "club de nuit intense man",
            "br540" to "baccarat rouge 540"
        )
    }
}

private val HEAVY_BADGE_TERMS = setOf(
    "warm spicy", "sweet", "caramel", "vanilla", "tobacco", "amber", "oud", "leather"
)

private val CLEAN_BADGE_TERMS = setOf(
    "citrus", "aquatic", "green", "aromatic", "clean", "musky", "fresh", "woody"
)

private fun heavyDominant(perfume: Perfume): Boolean =
    perfume.accords.take(3).any { it.score >= 70 && it.name.lowercase() in HEAVY_BADGE_TERMS }

/**
 * Season-consistency guard for a curated tag: High Heat King only survives
 * when summer is dominant (summer > winter, summer > fall, share >= 0.40)
 * without heavy accords dominating; a winter-dominant bottle degrades to a
 * winter badge instead. Mirrors web `correctSeasonTag` exactly.
 */
internal fun correctSeasonTag(tag: String, perfume: Perfume): String? {
    val winter = perfume.winter
    val summer = perfume.summer
    val autumn = perfume.autumn
    val total = winter + perfume.spring + summer + autumn
    if (total <= 0) return tag
    val summerShare = summer.toDouble() / total
    val winterShare = winter.toDouble() / total
    val heavy = heavyDominant(perfume)
    val summerDominant = summer > winter && summer > autumn && summerShare >= 0.40
    val winterDominant = winter > summer && winter >= autumn && winterShare >= 0.35
    return when (tag) {
        "high_heat_king" -> when {
            summerDominant && !heavy -> tag
            winterDominant -> if (perfume.sillageAvg >= 2.8f) "cold_weather_beast" else "winter_king"
            else -> null
        }
        "winter_beast" -> if (summerDominant && !heavy) "high_heat_king" else tag
        else -> tag
    }
}

/**
 * Season-dominant archetype synthesized from catalogue votes. Winter-top
 * (share >= 0.40) -> Winter King / Cold Weather Beast (sillage >= 2.8);
 * summer-top (share >= 0.40, no heavy dominance) -> High Heat King when
 * longevity/sillage are strong, else Summer Fresh. Null when undominated.
 */
internal fun seasonBadgeTag(perfume: Perfume): String? {
    val winter = perfume.winter
    val spring = perfume.spring
    val summer = perfume.summer
    val autumn = perfume.autumn
    val total = winter + spring + summer + autumn
    if (total <= 0) return null
    if (winter >= summer && winter >= autumn && winter >= spring && winter.toDouble() / total >= 0.40) {
        return if (perfume.sillageAvg >= 2.8f) "cold_weather_beast" else "winter_king"
    }
    if (summer > winter && summer >= autumn && summer >= spring &&
        summer.toDouble() / total >= 0.40 && !heavyDominant(perfume)
    ) {
        return if (perfume.sillageAvg >= 2.8f || perfume.longevityAvg >= 3.8f) {
            "high_heat_king"
        } else {
            "summer_fresh"
        }
    }
    return null
}

/**
 * Non-dominant fallback (no season reaches 0.40 share): clean moderate
 * bottles read Office Safe; everything else is an All-Season Staple. Null
 * when there are no season votes at all (insufficient stats).
 */
internal fun versatileBadgeTag(perfume: Perfume): String? {
    val votes = listOf(perfume.winter, perfume.spring, perfume.summer, perfume.autumn)
    val total = votes.sum()
    if (total <= 0) return null
    if (votes.max() .toDouble() / total >= 0.40) return null
    val cleanTop = perfume.accords.any { it.name.lowercase() in CLEAN_BADGE_TERMS }
    return if (cleanTop && perfume.sillageAvg <= 2.8f) "office_safe" else "all_season_staple"
}

object CommunityCalibrationLoader {

    /** SHA-256 of the shipped assets/community_calibration.json (integrity gate). */
    const val EXPECTED_SHA256: String =
        "202f8cac4345832feaf994f62b27bec42e74271a671ea6e3b3e5a720eda70211"

    private const val ASSET_NAME = "community_calibration.json"

    /** Loads + verifies the asset on IO; any failure yields null (no calibration). */
    suspend fun load(context: Context): CommunityCalibration? = withContext(Dispatchers.IO) {
        val bytes = runCatching {
            context.assets.open(ASSET_NAME).use { it.readBytes() }
        }.getOrNull() ?: return@withContext null
        parseVerified(bytes)
    }

    /** SHA-256 gate + parse. Null on mismatch or malformed JSON (fail-safe). */
    fun parseVerified(
        bytes: ByteArray,
        expectedSha256: String = EXPECTED_SHA256
    ): CommunityCalibration? {
        if (!sha256Hex(bytes).equals(expectedSha256, ignoreCase = true)) return null
        return runCatching { parse(bytes) }.getOrNull()
    }

    /** Parses without the hash gate (unit fixtures). Values are clamped to spec bounds. */
    fun parse(bytes: ByteArray): CommunityCalibration {
        val root = JSONObject(bytes.toString(Charsets.UTF_8))
        val bottlesJson: JSONArray = root.optJSONArray("bottles") ?: JSONArray()
        val bottles = ArrayList<CommunityBottle>(bottlesJson.length())
        val seenBottles = HashSet<String>()
        for (i in 0 until bottlesJson.length()) {
            val raw = bottlesJson.optJSONObject(i) ?: continue
            val name = raw.optString("name").trim()
            val brand = raw.optString("brand").trim()
            if (name.isBlank()) continue
            val dedupeKey = brand.lowercase() + "|" + name.lowercase()
            if (!seenBottles.add(dedupeKey)) continue
            val tagsJson = raw.optJSONArray("tags") ?: JSONArray()
            val tags = ArrayList<String>(tagsJson.length())
            for (t in 0 until tagsJson.length()) {
                tagsJson.optString(t).trim().takeIf { it.isNotBlank() }?.let { tags += it }
            }
            bottles += CommunityBottle(
                name = name,
                brand = brand,
                tags = tags,
                heatMod = raw.optInt("heat_mod", 0).coerceIn(-12, 12),
                humidityMod = raw.optInt("humidity_mod", 0).coerceIn(-12, 12),
                coldMod = raw.optInt("cold_mod", 0).coerceIn(-12, 12),
                note = raw.optString("note").trim()
            )
        }

        val combosJson: JSONArray = root.optJSONArray("curated_combos") ?: JSONArray()
        val combos = ArrayList<CommunityCombo>(combosJson.length())
        val seenCombos = HashSet<String>()
        for (i in 0 until combosJson.length()) {
            val raw = combosJson.optJSONObject(i) ?: continue
            val baseName = raw.optString("base_name").trim()
            val topperName = raw.optString("topper_name").trim()
            if (baseName.isBlank() || topperName.isBlank()) continue
            val dedupeKey = listOf(baseName.lowercase(), topperName.lowercase()).sorted().joinToString(";")
            if (!seenCombos.add(dedupeKey)) continue
            combos += CommunityCombo(
                baseName = baseName,
                baseBrand = raw.optString("base_brand").trim(),
                topperName = topperName,
                topperBrand = raw.optString("topper_brand").trim(),
                baseArchetype = raw.optString("base_archetype").trim(),
                topperArchetype = raw.optString("topper_archetype").trim(),
                synergyBoost = raw.optInt("synergy_boost", 0).coerceIn(8, 15),
                order = raw.optString("order").trim(),
                insight = raw.optString("insight").trim()
            )
        }
        return CommunityCalibration(bottles, combos)
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    internal fun clampModifierDisplay(value: Int): Int = value.coerceIn(-12, 12)
}
