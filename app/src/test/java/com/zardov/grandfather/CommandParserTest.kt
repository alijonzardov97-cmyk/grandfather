package com.zardov.grandfather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    @Test
    fun callWithDative() {
        assertEquals(Command.Call("ивану"), CommandParser.parse("Позвони Ивану"))
    }

    @Test
    fun callWithPoliteWord() {
        assertEquals(Command.Call("внуку алижону"), CommandParser.parse("Позвони внуку Алижону, пожалуйста"))
    }

    @Test
    fun readSms() {
        assertEquals(Command.ReadSms, CommandParser.parse("прочитай сообщения"))
        assertEquals(Command.ReadSms, CommandParser.parse("Прочитай смс"))
    }

    @Test
    fun unknown() {
        assertEquals(Command.Unknown, CommandParser.parse("какая погода"))
        assertEquals(Command.Unknown, CommandParser.parse(null))
        assertEquals(Command.Unknown, CommandParser.parse("позвони"))
    }

    @Test
    fun nameMatchingHandlesCases() {
        assertTrue(CommandParser.nameScore("ивану", "Иван Петров") >= 0.99)
        assertTrue(CommandParser.nameScore("марии", "Мария") >= 0.99)
        assertEquals(0.0, CommandParser.nameScore("сергею", "Иван Петров"), 0.0001)
    }
}
