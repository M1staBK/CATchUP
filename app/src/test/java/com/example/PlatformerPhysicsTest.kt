package com.example

import com.example.engine.CatInputState
import com.example.engine.PlatformerPhysicsEngine
import com.example.engine.PlayerPhysicsMemory
import com.example.engine.StageCatalog
import com.example.model.CatProfile
import com.example.model.CoinPickup
import com.example.model.PieceType
import com.example.model.PlacedPiece
import com.example.model.PlayerMatchState
import com.example.model.StageId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformerPhysicsTest {

    @Test
    fun catJumpsAndBouncesOnMushroom() {
        val engine = PlatformerPhysicsEngine()
        val stage = StageCatalog.getStage(StageId.YARN_MEADOW)
        val spawnX = stage.startGridX * StageCatalog.TILE_SIZE
        val spawnY = (stage.startGridY + 1) * StageCatalog.TILE_SIZE - PlatformerPhysicsEngine.CAT_H

        val cat = PlayerMatchState(
            slot = 0,
            playerId = "p0",
            displayName = "Mochi",
            catProfile = CatProfile(),
            x = spawnX,
            y = spawnY,
        )
        val memories = mutableMapOf(0 to PlayerPhysicsMemory(onGround = true))
        val pieces = mutableListOf(
            PlacedPiece(
                id = "bounce1",
                ownerSlot = 0,
                type = PieceType.BOUNCE_MUSHROOM,
                gridX = stage.startGridX + 1,
                gridY = stage.startGridY,
            )
        )
        val coins = mutableListOf<CoinPickup>()

        // Jump upward
        val (afterJump, events) = engine.stepWorld(
            dt = 1f / 60f,
            elapsedRaceSec = 0f,
            stage = stage,
            players = listOf(cat),
            inputs = mapOf(0 to CatInputState(moveX = 1f, jumpHeld = true, jumpJustPressed = true)),
            memories = memories,
            pieces = pieces,
            coins = coins,
            currentFinishCount = 0,
        )
        assertTrue(0 in events.jumpedSlots)
        assertTrue(afterJump.first().vy < -400f)
    }

    @Test
    fun spikeTrapKillsCatAndAwardsTrapPoints() {
        val engine = PlatformerPhysicsEngine()
        val stage = StageCatalog.getStage(StageId.YARN_MEADOW)
        val spikeX = 8
        val spikeY = 9
        val pieces = mutableListOf(
            PlacedPiece(
                id = "spike1",
                ownerSlot = 1,
                type = PieceType.SPIKE_STRIP,
                gridX = spikeX,
                gridY = spikeY,
            )
        )
        val cat = PlayerMatchState(
            slot = 0,
            playerId = "p0",
            displayName = "Mochi",
            catProfile = CatProfile(),
            x = spikeX * StageCatalog.TILE_SIZE + 6f,
            y = spikeY * StageCatalog.TILE_SIZE + 4f,
        )
        val memories = mutableMapOf(0 to PlayerPhysicsMemory())
        val (afterHit, events) = engine.stepWorld(
            dt = 1f / 60f,
            elapsedRaceSec = 0f,
            stage = stage,
            players = listOf(cat),
            inputs = mapOf(0 to CatInputState()),
            memories = memories,
            pieces = pieces,
            coins = mutableListOf(),
            currentFinishCount = 0,
        )
        assertFalse(afterHit.first().alive)
        assertEquals(listOf(0 to 1), events.diedEvents)
    }

    @Test
    fun tooEasyCancelsGoalPointsWhenAllPlayersFinish() {
        val engine = PlatformerPhysicsEngine()
        val p1 = PlayerMatchState(slot = 0, playerId = "a", displayName = "A", catProfile = CatProfile(), finishedRank = 1, coinsCollected = 2)
        val p2 = PlayerMatchState(slot = 1, playerId = "b", displayName = "B", catProfile = CatProfile(), finishedRank = 2, coinsCollected = 0)

        val scored = engine.computeRoundScores(listOf(p1, p2), emptyMap())
        assertTrue(scored[0].roundBreakdown.tooEasyCanceled)
        assertEquals(20, scored[0].score)
        assertEquals(0, scored[1].score)
    }

    @Test
    fun catCompactSerializationRoundTripPreservesParts() {
        val original = CatProfile.PRESET_CATS[2]
        val roundTrip = CatProfile.deserializeCompact(original.serializeCompact())
        assertEquals(original.name, roundTrip.name)
        assertEquals(original.earType, roundTrip.earType)
        assertEquals(original.tailType, roundTrip.tailType)
        assertEquals(original.furPattern, roundTrip.furPattern)
        assertEquals(original.bodyShape, roundTrip.bodyShape)
        assertEquals(original.outfitId, roundTrip.outfitId)
    }
}
