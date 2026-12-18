package com.frigopro.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Les courbes contre des tables de fabricants.
 *
 * `CourbesSaturationTest` éprouve leur cohérence interne, et `genere-courbes.py`
 * les recalcule ; mais tous deux viennent de CoolProp. Ces points-ci viennent
 * d'ailleurs — les tables publiées par Honeywell et Hudson Technologies, en
 * psig et en °F, converties ici sans arrondi — et c'est ce qui en fait un
 * contrôle : une erreur de l'équation d'état ou de la composition d'un mélange
 * s'y verrait. Les mélanges à glissement sont choisis exprès, ce sont eux que
 * la première version des courbes avait faux.
 */
class CourbesReferencesTest {

    private fun barAbs(psig: Double) = (psig + 14.696) * 0.0689476
    private fun celsius(fahrenheit: Double) = (fahrenheit - 32) / 1.8

    private fun verifier(fluide: String, psig: Double, bulleF: Double, roseeF: Double) {
        val lecture = CourbesSaturation.temperatureA(fluide, barAbs(psig))!!
        assertEquals("$fluide bulle à $psig psig", celsius(bulleF), lecture.temperatureBulleC, TOLERANCE_K)
        assertEquals("$fluide rosée à $psig psig", celsius(roseeF), lecture.temperatureRoseeC, TOLERANCE_K)
    }

    @Test
    fun `R-448A selon Honeywell`() {
        verifier("R448A", 304.0, 115.9, 123.8)
        verifier("R448A", 43.0, 8.2, 18.7)
    }

    @Test
    fun `R-454B selon Honeywell`() {
        verifier("R454B", 100.0, 34.1, 36.3)
        verifier("R454B", 360.0, 112.7, 114.8)
    }

    @Test
    fun `R-448A selon Hudson, en pressions`() {
        // 100 °F : liquide 244 psig, vapeur 214 psig.
        val t = celsius(100.0)
        val (bulle, rosee) = CourbesSaturation.pressionA("R448A", t)!!
        assertEquals(barAbs(244.0), bulle, 0.1)
        assertEquals(barAbs(214.0), rosee, 0.1)
    }

    private companion object {
        /**
         * Ce que permettent l'arrondi des tables publiées et l'interpolation par
         * pas de 5 K. L'écart le plus grand relevé est de 0,3 K, sur la rosée du
         * R-448A en évaporation basse : les fabricants n'ont pas tout à fait les
         * mêmes paramètres de mélange que CoolProp, et c'est en dessous de ce
         * qu'affiche un manifold.
         */
        const val TOLERANCE_K = 0.4
    }
}
