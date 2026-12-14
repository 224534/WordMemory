package com.sunnyweather.wordmemory.logic.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BookTest {

    @Test
    fun 新建单词本时使用默认值() {
        val book = Book(parentId = 0, name = "四级词汇", isFile = true)

        assertEquals(0L, book.id) // id = 0 表示交给 Room 自增
        assertEquals(0L, book.parentId)
        assertEquals("四级词汇", book.name)
        assertTrue(book.isFile)
    }

    @Test
    fun 根目录的父节点固定为负一() {
        val root = Book(0, -1, "根目录", false)

        assertEquals(-1L, root.parentId)
        assertFalse(root.isFile)
    }

    @Test
    fun copy出来的对象改名不影响原对象() {
        val origin = Book(5, 0, "旧名字", false)
        val copied = origin.copy()

        assertNotSame(origin, copied)
        copied.name = "新名字"

        assertEquals("旧名字", origin.name)
        assertEquals("新名字", copied.name)
        assertEquals(5L, copied.id)
        assertEquals(0L, copied.parentId)
    }
}
