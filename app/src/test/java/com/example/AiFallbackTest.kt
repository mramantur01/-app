package com.example

import com.example.data.firebase.AiModel
import com.example.data.firebase.AiRouteAssistant
import com.example.data.firebase.AiStreamEvent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the model is silent, the ready answers of the app are used instead of nothing. */
class AiFallbackTest {
    private object Silent : AiModel {
        override fun stream(prompt: String): Flow<String> = flow { awaitCancellation() }
        override suspend fun answer(prompt: String): String? = awaitCancellation()
    }

    private class Ready(private val text: String) : AiModel {
        override fun stream(prompt: String): Flow<String> = flowOf("Привет", ", ", "Ош")
        override suspend fun answer(prompt: String): String? = text
    }

    @Test
    fun silentModelGivesTheReadyAnswer() = runTest {
        val ai = AiRouteAssistant(Silent)
        assertEquals("I'm coming out in 2 minutes.", ai.translateChatMessage("Я выхожу", "EN", offlineMode = false))
        val order = ai.parseVoiceOrderCommand("комфорт до ЦУМ", "Бишкек", offlineMode = false)
        assertEquals("comfort", order.tariffId)
    }

    @Test
    fun voiceOrderIsReadLineByLine() = runTest {
        val order = AiRouteAssistant(Ready("PICKUP=Чуй 203\nDROPOFF=Аэропорт Манас\nTARIFF=business\nQUIET=true\nAC=\nLUGGAGE=false"))
            .parseVoiceOrderCommand("поехали", "Бишкек", offlineMode = false)
        assertEquals("Чуй 203", order.pickupQuery)
        assertEquals("Аэропорт Манас", order.dropoffQuery)
        assertEquals("business", order.tariffId)
        assertEquals(true, order.quietRide)
        assertEquals(false, order.luggageHelp)
    }

    @Test
    fun answerGrowsPieceByPiece() = runTest {
        val events = AiRouteAssistant(Ready("")).streamRouteAdvice("Куда поехать?", "Бишкек", "RU").toList()
        assertTrue(events.contains(AiStreamEvent.Chunk("Привет, ")))
        assertEquals(AiStreamEvent.Complete("Привет, Ош"), events.last())
    }
}
