package dev.quietinbox.feature.settings

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import java.io.File

class NoticeTest : FunSpec({
    val notice = File("src/main/res/raw/notice.txt").readText()
    val lines = noticeLines(notice)
    fun words(text: String) = text.split(Regex("\\s+")).filter { it.isNotEmpty() && it != "-" && it != "*" }

    test("the licence page leaves out no word of the notice") {
        lines.flatMap { words(it.text) } shouldBe words(notice)
    }

    test("the headings are headings, and the three conditions of each BSD licence are points of their own") {
        lines.filter { it.kind == PolicyLine.Kind.HEADING }.map { it.text } shouldBe listOf("THE LIBRARIES IN THE APP", "SQLCIPHER FOR ANDROID", "PROTOCOL BUFFERS")
        val points = lines.filter { it.kind == PolicyLine.Kind.ITEM }.map { it.text }
        points.count { it.startsWith("Redistributions of source code must retain the above copyright notice, this list") } shouldBe 2
        points.count { it.startsWith("Redistributions in binary form must reproduce the above copyright notice, this list") } shouldBe 2
        points.count { it.startsWith("Neither the name of") } shouldBe 2
        lines.map { it.text } shouldContainAll listOf("Copyright (c) 2008-2023, ZETETIC LLC All rights reserved.", "Copyright 2008 Google Inc.  All rights reserved.")
    }
})
