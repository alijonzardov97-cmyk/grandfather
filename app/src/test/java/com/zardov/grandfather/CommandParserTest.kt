package com.zardov.grandfather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {

    private fun p(s: String) = CommandParser.parse(s)

    @Test
    fun callWithDative() {
        assertEquals(Command.Call("ивану"), p("Позвони Ивану"))
    }

    @Test
    fun callWithPoliteWord() {
        assertEquals(Command.Call("внуку алижону"), p("Позвони внуку Алижону, пожалуйста"))
    }

    @Test
    fun smsRead() {
        assertEquals(Command.ReadSms, p("прочитай сообщения"))
        assertEquals(Command.ReadSms, p("Прочитай смс"))
        assertEquals(Command.ReadLastSms, p("прочитай последнее сообщение"))
    }

    @Test
    fun smsSend() {
        assertEquals(Command.SendSms("ивану", "Я приду вечером"), p("Напиши Ивану, что я приду вечером"))
        assertEquals(Command.SendSms("марии ивановой", "Позвони мне"), p("отправь смс Марии Ивановой что позвони мне"))
    }

    @Test
    fun unknown() {
        assertEquals(Command.Unknown, p("какая погода"))
        assertEquals(Command.Unknown, CommandParser.parse(null))
        assertTrue(p("позвони") is Command.Hint)
    }

    @Test
    fun alarms() {
        assertEquals(Command.SetAlarm(7, 0), p("Разбуди меня в семь утра"))
        assertEquals(Command.SetAlarm(8, 30), p("Поставь будильник на 8:30"))
        assertEquals(Command.SetAlarm(21, 0), p("разбуди меня в девять вечера"))
        assertEquals(Command.SetAlarm(8, 30), p("поставь будильник на восемь тридцать"))
        assertEquals(Command.AlarmIn(3600), p("разбуди меня через час"))
        assertEquals(Command.AlarmIn(1800), p("разбуди через полчаса"))
    }

    @Test
    fun timers() {
        assertEquals(Command.SetTimer(600), p("Таймер на десять минут"))
        assertEquals(Command.SetTimer(7200), p("поставь таймер на 2 часа"))
        assertEquals(Command.SetTimer(150), p("таймер на 2 минуты 30 секунд"))
    }

    @Test
    fun info() {
        assertEquals(Command.Time, p("который час"))
        assertEquals(Command.Date, p("какое сегодня число"))
        assertEquals(Command.Battery, p("сколько заряда"))
        assertEquals(Command.CalendarToday, p("что у меня сегодня"))
        assertEquals(Command.Birthdays, p("у кого сегодня день рождения"))
    }

    @Test
    fun phoneControl() {
        assertEquals(Command.Torch(true), p("включи фонарик"))
        assertEquals(Command.Torch(false), p("выключи фонарик"))
        assertEquals(Command.VolUp, p("сделай погромче"))
        assertEquals(Command.VolDown, p("потише"))
        assertEquals(Command.VolMax, p("громкость на максимум"))
        assertEquals(Command.Mute, p("выключи звук"))
        assertEquals(Command.Unmute, p("включи звук"))
        assertEquals(Command.BrightUp, p("ярче"))
        assertEquals(Command.Dnd(true), p("включи не беспокоить"))
        assertEquals(Command.OpenApp("whatsapp"), p("открой ватсап"))
        assertEquals(Command.OpenApp("camera"), p("включи камеру"))
        assertEquals(Command.Music, p("включи музыку"))
        assertEquals(Command.Balance, p("какой баланс"))
    }

    @Test
    fun healthAndNotes() {
        assertEquals(Command.PillTaken, p("я выпил таблетку"))
        assertEquals(Command.PillToday, p("что я пил сегодня"))
        assertEquals(Command.BpRecord(listOf(120, 80)), p("запиши давление сто двадцать на восемьдесят"))
        assertEquals(Command.BpRead, p("прочитай давление"))
        assertEquals(Command.NoteAdd("Купить хлеб"), p("запиши заметку купить хлеб"))
        assertEquals(Command.NoteRead, p("прочитай заметки"))
        assertEquals(Command.NoteClear, p("удали заметки"))
    }

    @Test
    fun safetyAndService() {
        assertEquals(Command.Sos, p("помогите"))
        assertEquals(Command.Sos, p("мне плохо"))
        assertEquals(Command.Ambulance, p("вызови скорую"))
        assertEquals(Command.Repeat, p("повтори"))
        assertEquals(Command.Stop, p("стоп"))
        assertEquals(Command.Help, p("что ты умеешь"))
        assertEquals(Command.HangUp, p("положи трубку"))
        assertEquals(Command.MissedCalls, p("кто мне звонил"))
        assertEquals(Command.CallBack, p("перезвони"))
        assertEquals(Command.Joke, p("расскажи анекдот"))
    }

    @Test
    fun yesNo() {
        assertEquals(true, CommandParser.yesNo("да, отправляй"))
        assertEquals(false, CommandParser.yesNo("нет"))
        assertEquals(false, CommandParser.yesNo("не надо"))
        assertNull(CommandParser.yesNo("может быть"))
    }

    @Test
    fun nameMatchingHandlesCases() {
        assertTrue(CommandParser.nameScore("ивану", "Иван Петров") >= 0.99)
        assertTrue(CommandParser.nameScore("марии", "Мария") >= 0.99)
        assertEquals(0.0, CommandParser.nameScore("сергею", "Иван Петров"), 0.0001)
    }

    @Test
    fun numbers() {
        assertEquals(listOf(125), RuNumbers.extract(listOf("сто", "двадцать", "пять")))
        assertEquals(listOf(8, 30), RuNumbers.extract(listOf("восемь", "тридцать")))
        assertEquals(listOf(2025), RuNumbers.extract(listOf("две", "тысячи", "двадцать", "пять")))
        assertEquals(listOf(12, 7), RuNumbers.extract(listOf("12", "и", "семь")))
    }

    @Test
    fun calc() {
        fun c(s: String) = Calc.evaluate(Text.tokens(Text.normalize(s)))
        assertEquals(84.0, c("сколько будет двенадцать умножить на семь")!!, 1e-9)
        assertEquals(125.0, c("сто плюс двадцать пять")!!, 1e-9)
        assertEquals(2.5, c("10 разделить на 4")!!, 1e-9)
        assertEquals(14.0, c("2 плюс 3 умножить на 4")!!, 1e-9)
        assertEquals(-2.0, c("минус пять плюс три")!!, 1e-9)
        assertNull(c("5 разделить на 0"))
        assertEquals("84", Calc.format(84.0))
        assertEquals("2,5", Calc.format(2.5))
    }

    @Test
    fun eyes() {
        assertEquals(Command.ReadText, p("Что здесь написано"))
        assertEquals(Command.ReadText, p("прочитай ценник"))
        assertEquals(Command.WhatColor, p("какого это цвета"))
        assertEquals(Command.ReadScreen, p("что на экране"))
        assertEquals(Command.ReadSms, p("прочитай сообщения"))
    }

    @Test
    fun colors() {
        assertEquals("красный", ColorNamer.name(220, 20, 20))
        assertEquals("белый", ColorNamer.name(250, 250, 250))
        assertEquals("чёрный", ColorNamer.name(5, 5, 5))
        assertEquals("зелёный", ColorNamer.name(20, 180, 40))
        assertEquals("синий", ColorNamer.name(20, 40, 200))
    }

    @Test
    fun ocrClean() {
        assertEquals("Аспирин 500 мг. Принимать после еды", Ocr.clean("Аспирин 500 мг\n\nПринимать после еды ~|"))
    }
}
