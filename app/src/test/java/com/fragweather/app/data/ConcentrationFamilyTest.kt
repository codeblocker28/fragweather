package com.fragweather.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Concentration families are derived purely from perfumes.db rows: sibling
 * variants share brand + base name, and each row's name carries its marker.
 * Fixtures mirror the real rows verified in the shipped catalogue.
 */
class ConcentrationFamilyTest {

    private fun p(id: Long, name: String, brand: String) =
        Perfume(id = id, name = name, brand = brand)

    // Real rows: SELECT id,name,brand,collection FROM perfumes
    // WHERE lower(name) LIKE '%liquid brun%' / '%club de nuit intense%'
    private val liquidBrun = p(94713, "Liquid Brun", "French Avenue")
    private val liquidBrunLE = p(123526, "Liquid Brun Limited Edition", "French Avenue")

    private val cdniBase = p(34696, "Club de Nuit Intense Man", "Armaf")
    private val cdniParfum = p(72842, "Club de Nuit Intense Man Parfum", "Armaf")
    private val cdniExtrait = p(102813, "Club De Nuit Intense Man Extrait", "Armaf")
    private val cdniExtreme = p(112775, "Club de Nuit Intense Man Extreme Edition", "Armaf")
    private val cdniLEParfum = p(77861, "Club de Nuit Intense Man Limited Edition Parfum", "Armaf")
    private val cdniOil = p(87359, "Club De Nuit Intense Man Perfume Oil", "Armaf")
    private val cdniWomanOil = p(88209, "Club de Nuit Intense Woman Perfume Oil", "Armaf")
    private val cdniUnisex = p(27656, "Club de Nuit Intense", "Armaf")
    private val cdniOverdose = p(136770, "Club De Nuit Intense Overdose", "Armaf")

    private val armafRows = listOf(
        cdniBase, cdniParfum, cdniExtrait, cdniExtreme, cdniLEParfum,
        cdniOil, cdniWomanOil, cdniUnisex, cdniOverdose
    )

    @Test
    fun `single concentration fragrance exposes only EDP`() {
        val family = ConcentrationFamily.family(listOf(liquidBrun, liquidBrunLE), liquidBrun)
        assertEquals(listOf(liquidBrun.id), family.map { it.id })
        assertEquals(listOf("EDP"), ConcentrationFamily.labels(family.filter { !it.isAttarProduct }))
        assertTrue(family.none { it.isAttarProduct })
    }

    @Test
    fun `multi concentration fragrance exposes its real database concentrations`() {
        val family = ConcentrationFamily.family(armafRows, cdniBase)
        val sprayLabels = ConcentrationFamily.labels(family.filter { !it.isAttarProduct })
        // Real rows (verified in perfumes.db): the base row is unlabeled, so
        // with explicit Parfum/Extrait siblings it resolves to EDT. The
        // Limited/Extreme editions are their own families, and woman/
        // unisex/overdose rows are different fragrances.
        assertEquals(listOf("EDT", "Parfum", "Extrait"), sprayLabels)
        assertEquals(
            setOf(cdniBase.id, cdniParfum.id, cdniExtrait.id, cdniOil.id),
            family.map { it.id }.toSet()
        )
        // The Perfume Oil sibling is the family's real attar variant.
        val attarLabels = ConcentrationFamily.labels(family.filter { it.isAttarProduct })
        assertEquals(listOf("Pure Oil"), attarLabels)
    }

    @Test
    fun `unlabeled base resolves to EDT when explicit EDP or Parfum siblings exist`() {
        // Spec ordering case: base + Eau de Parfum + Parfum rows render
        // EDT, EDP, Parfum (synthetic EDP row; the shipped DB carries the
        // Parfum/Extrait siblings, covered by the real-rows test above).
        val syntheticEdp = p(999001, "Club de Nuit Intense Man Eau de Parfum", "Armaf")
        val family = ConcentrationFamily.family(listOf(cdniBase, syntheticEdp, cdniParfum) + armafRows, cdniBase)
        assertEquals(
            listOf("EDT", "EDP", "Parfum", "Extrait"),
            ConcentrationFamily.labels(family.filter { !it.isAttarProduct })
        )
        assertEquals("EDT", ConcentrationFamily.familyLabels(family)[cdniBase.id])
    }

    @Test
    fun `sauvage and bleu de chanel families order EDT EDP Parfum Extrait Elixir`() {
        // Real Dior rows: Sauvage (unlabeled EDT), Eau de Parfum, Parfum,
        // Elixir, Extrait (+ distractors with different base names).
        val sauvage = p(31861, "Sauvage", "Dior")
        val sauvageRows = listOf(
            sauvage,
            p(48100, "Sauvage Eau de Parfum", "Dior"),
            p(56324, "Sauvage Parfum", "Dior"),
            p(68415, "Sauvage Elixir", "Dior"),
            p(138704, "Sauvage Extrait", "Dior"),
            p(231, "Eau Sauvage", "Dior"),
            p(95863, "Sauvage Eau Forte", "Dior"),
            p(114982, "Sauvage Eau de Toilette Into The Wild", "Dior")
        )
        val sauvageFamily = ConcentrationFamily.family(sauvageRows, sauvage)
        assertEquals(
            listOf("EDT", "EDP", "Parfum", "Extrait", "Elixir"),
            ConcentrationFamily.labels(sauvageFamily)
        )

        // Real Chanel rows: Bleu de Chanel (unlabeled EDT) + EDP + Parfum.
        val bleu = p(9099, "Bleu de Chanel", "Chanel")
        val bleuRows = listOf(
            bleu,
            p(25967, "Bleu de Chanel Eau de Parfum", "Chanel"),
            p(49912, "Bleu de Chanel Parfum", "Chanel"),
            p(67790, "Bleu de Chanel All-Over Spray", "Chanel")
        )
        assertEquals(
            listOf("EDT", "EDP", "Parfum"),
            ConcentrationFamily.labels(ConcentrationFamily.family(bleuRows, bleu))
        )
    }

    @Test
    fun `labels come from name markers without inventing variants`() {
        assertEquals("EDP", ConcentrationFamily.label(p(1, "Sauvage", "Dior")))
        assertEquals("EDP", ConcentrationFamily.label(p(2, "Shalimar Eau de Parfum", "Guerlain")))
        assertEquals("EDT", ConcentrationFamily.label(p(3, "Acqua Di Gio EDT", "Armani")))
        assertEquals("Parfum", ConcentrationFamily.label(p(4, "Allure Parfum", "Chanel")))
        assertEquals("Extrait", ConcentrationFamily.label(p(5, "X Extrait de Parfum", "House")))
        assertEquals("Pure Oil", ConcentrationFamily.label(p(6, "Dehn El Oud Malaki", "Swiss Arabian")))
        assertEquals("Musk Oil", ConcentrationFamily.label(p(7, "Pure Musk Oil", "House")))
    }

    @Test
    fun `base key strips concentration suffixes but keeps editions`() {
        assertEquals(
            ConcentrationFamily.baseKey("Club de Nuit Intense Man Parfum"),
            ConcentrationFamily.baseKey("Club De Nuit Intense Man")
        )
        assertEquals(
            ConcentrationFamily.baseKey("Club De Nuit Intense Man Perfume Oil"),
            ConcentrationFamily.baseKey("Club de Nuit Intense Man")
        )
        assertEquals(
            "club de nuit intense man limited edition",
            ConcentrationFamily.baseKey("Club de Nuit Intense Man Limited Edition Parfum 2024")
        )
        assertEquals(
            ConcentrationFamily.baseKey("Liquid Brun"),
            ConcentrationFamily.baseKey("Liquid Brun EDP")
        )
    }
}
