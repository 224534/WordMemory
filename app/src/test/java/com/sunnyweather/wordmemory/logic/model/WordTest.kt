package com.sunnyweather.wordmemory.logic.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordTest {

    @Test
    fun 新建单词时使用默认值() {
        val word = Word(ownerId = 10)

        assertEquals(0L, word.id) // id = 0 表示交给 Room 自增
        assertEquals(10L, word.ownerId)
        assertEquals("", word.word)
        assertEquals("", word.translate)
        assertFalse(word.isLiked)
    }

    @Test
    fun copy出来的对象与原对象互相独立() {
        val origin = Word(1, 2, "apple", "苹果", true)
        val copied = origin.copy(word = "banana")

        assertEquals("apple", origin.word)
        assertEquals("banana", copied.word)
        assertEquals(1L, copied.id)
        assertEquals(2L, copied.ownerId)
        assertTrue(copied.isLiked)
    }

    @Test
    fun 可变字段可以直接修改() {
        val word = Word(3, 4, "cat", "猫", false)

        word.word = "dog"
        word.translate = "狗"
        word.isLiked = true

        assertEquals("dog", word.word)
        assertEquals("狗", word.translate)
        assertTrue(word.isLiked)
    }

    @Test
    fun 相等性由全部字段共同决定() {
        assertEquals(Word(1, 2, "a", "b", false), Word(1, 2, "a", "b", false))
        assertNotEquals(Word(1, 2, "a", "b", false), Word(1, 2, "a", "b", true))
        assertNotEquals(Word(1, 2, "a", "b", false), Word(2, 2, "a", "b", false))
    }

    @Test
    fun Tip保存提示文本与颜色资源() {
        val tip = Tip("正确！", 1)

        assertEquals("正确！", tip.tip)
        assertEquals(1, tip.color)

        tip.tip = "错误"
        tip.color = 2
        assertEquals("错误", tip.tip)
        assertEquals(2, tip.color)
    }
}
