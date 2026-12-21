package com.ferlagod.rocinante.data.repository

import com.ferlagod.rocinante.data.model.ShelfBookItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfPagingTest {

    private fun book(id: String) = ShelfBookItem(id = id, title = id, cover = null)

    @Test
    fun `sigue aunque la pagina repita libros si la instancia dice que hay otra`() {
        val result = ShelfPaging.Result(listOf(book("a")), hasNext = true)
        assertTrue(ShelfPaging.shouldContinue(result, newItems = emptyList()))
    }

    @Test
    fun `para cuando la instancia dice que es la ultima`() {
        val result = ShelfPaging.Result(listOf(book("a")), hasNext = false)
        assertFalse(ShelfPaging.shouldContinue(result, newItems = listOf(book("a"))))
    }

    @Test
    fun `sin enlace a la siguiente para cuando no llega nada nuevo`() {
        val result = ShelfPaging.Result(listOf(book("a")), hasNext = null)
        assertFalse(ShelfPaging.shouldContinue(result, newItems = emptyList()))
        assertTrue(ShelfPaging.shouldContinue(result, newItems = listOf(book("a"))))
    }

    @Test
    fun `una pagina vacia es el final`() {
        assertFalse(ShelfPaging.shouldContinue(ShelfPaging.Result(emptyList(), hasNext = true), emptyList()))
    }
}
