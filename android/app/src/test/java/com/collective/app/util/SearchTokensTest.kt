package com.collective.app.util

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Service search: what's indexed on each service, what a search queries, and how results are matched and ranked. */
class SearchTokensTest {

    private val laptopRepair = SearchTokens.forService("Laptop repair", "Screens, batteries and viruses", "tech", "Thabo Dlamini")

    @Test
    fun `title words are found from their start and from the middle`() {
        assertThat(laptopRepair).containsAtLeast("all:lap", "all:laptop", "all:top", "tech:pair")
    }

    @Test
    fun `the provider's name is searchable`() {
        assertThat(laptopRepair).containsAtLeast("all:thabo", "all:dlamini", "tech:lamin")
    }

    @Test
    fun `the category itself is searchable`() {
        assertThat(laptopRepair).contains("all:tech")
    }

    @Test
    fun `description words are indexed by their beginnings only`() {
        assertThat(laptopRepair).containsAtLeast("all:batt", "all:viruses")
        assertThat(laptopRepair).doesNotContain("all:ruses")
    }

    @Test
    fun `single letters and punctuation are not tokens`() {
        assertThat(SearchTokens.forService("A + B!", "", "", "")).isEmpty()
    }

    @Test
    fun `a search queries its longest word within the chosen category`() {
        assertThat(SearchTokens.queryToken("tech", "fix laptop")).isEqualTo("tech:laptop")
        assertThat(SearchTokens.queryToken(null, "Maths")).isEqualTo("all:maths")
        assertThat(SearchTokens.queryToken(null, " a ")).isNull()
    }

    @Test
    fun `the stored tokens contain the query token for a matching search`() {
        assertThat(laptopRepair).contains(SearchTokens.queryToken("tech", "top"))
        assertThat(laptopRepair).contains(SearchTokens.queryToken(null, "thabo"))
    }

    @Test
    fun `every word of a multi-word search has to match`() {
        val match = { q: String -> SearchTokens.matches(q, "Laptop repair", "Screens and batteries", "tech", "Thabo Dlamini") }
        assertThat(match("top thabo")).isTrue()
        assertThat(match("lap batt")).isTrue()
        assertThat(match("laptop cleaning")).isFalse()
        assertThat(match("tteries")).isFalse() // description: beginnings only
    }

    @Test
    fun `title matches rank above provider-only matches`() {
        val titleHit = SearchTokens.relevance("tutor", "Maths tutoring", "Aisha Patel")
        val nameHit = SearchTokens.relevance("aisha", "Poster design", "Aisha Patel")
        assertThat(titleHit).isGreaterThan(nameHit)
    }
}
