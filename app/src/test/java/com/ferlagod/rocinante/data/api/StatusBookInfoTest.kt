/*
 * Rocinante - Cliente Android para BookWyrm
 * Copyright (C) 2026 ferlagod
 *
 * Este programa es software libre: usted puede redistribuirlo y/o modificarlo
 * bajo los términos de la Licencia Pública General GNU publicada
 * por la Fundación para el Software Libre, ya sea la versión 3
 * de la Licencia, o (a su elección) cualquier versión posterior.
 */
package com.ferlagod.rocinante.data.api

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Lo que la tarjeta del feed saca de la cabecera de un estado: libro, autor, nota y spoiler.
 * El HTML imita al de BookWyrm, que va en el idioma de quien mira: aquí en italiano, para
 * asegurar que se lee por los enlaces y no por el texto.
 */
class StatusBookInfoTest {

    private fun parse(html: String) =
        BookWyrmScraper.parseStatusBookInfo(Jsoup.parse(html).body())

    @Test
    fun `saca titulo y autor de la cabecera`() {
        val info = parse(
            """
            <article><header><h3>
              <span itemprop="author"><a href="/user/ana"><span itemprop="name">Ana</span></a></span>
              citazione da <a href="/book/134966/s/desnudando-a-google">Desnudando a Google</a>
              di <a href="/author/27232/s/alejandro">Alejandro Suárez</a>
            </h3></header>
            <section><a href="/book/134966/s/desnudando-a-google"><img src="/c.jpg"></a></section></article>
            """
        )
        assertEquals("Desnudando a Google", info.title)
        assertEquals("Alejandro Suárez", info.author)
        assertNull(info.rating)
        assertNull(info.contentWarning)
    }

    @Test
    fun `la nota de una resena sale de su metadato`() {
        val info = parse(
            """
            <article><h3><a href="/book/1">Libro</a></h3>
            <span itemprop="reviewRating"><meta itemprop="ratingValue" content="3.5"></span></article>
            """
        )
        assertEquals(3.5, info.rating!!, 0.0)
    }

    @Test
    fun `una valoracion sin resena se cuenta por las estrellas de la cabecera`() {
        val info = parse(
            """
            <article><h3>valutato <a href="/book/1">Libro</a>:
              <span class="stars"><span class="icon icon-star-full"></span><span class="icon icon-star-full"></span>
              <span class="icon icon-star-half"></span><span class="icon icon-star-empty"></span></span>
            </h3>
            <section><span class="stars tag"><span class="icon icon-star-full"></span></span></section></article>
            """
        )
        assertEquals(2.5, info.rating!!, 0.0)
    }

    @Test
    fun `un spoiler da su aviso sin colar el contenido escondido`() {
        val info = parse(
            """
            <article><h3><a href="/book/1">Libro</a></h3>
            <div><p>Final del libro <button data-controls="show_status_cw_9">Mostra di più</button></p></div>
            <div id="show_status_cw_9" class="is-hidden"><p>El mayordomo fue el asesino</p></div></article>
            """
        )
        assertEquals("Final del libro", info.contentWarning)
    }

    @Test
    fun `sin enlace a un libro no hay titulo`() {
        val info = parse("<article><h3><a href=\"/user/ana\">Ana</a> ha scritto</h3><p>Hola</p></article>")
        assertNull(info.title)
        assertNull(info.author)
    }

    @Test
    fun `la accion de una nota generada sale de la cabecera`() {
        val info = parse(
            """
            <article><h3><span itemprop="author"><a href="/user/ana"><span itemprop="name">Ana</span></a></span>
              terminó de leer <a href="/book/7/s/x">Una biblioteca de verano</a> de <a href="/author/3">Mary Ann</a>
            </h3></article>
            """
        )
        assertEquals("terminó de leer", info.actionPhrase)
        assertEquals("Una biblioteca de verano", info.title)
    }
}
