package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class EarType(val label: String) {
    CLASSIC("Classic Point"),
    FOLDED("Scottish Fold"),
    LYNX("Tufted Lynx"),
    CURL("American Curl"),
    LOAF("Round Bear"),
}

enum class TailType(val label: String) {
    PLUME("Fluffy Plume"),
    BOBTAIL("Pom Bobtail"),
    WHIP("Sleek Whip"),
    RINGED("Raccoon Ring"),
    BOLT("Spark Bolt"),
}

enum class FurPattern(val label: String) {
    SOLID("Solid Plush"),
    TUXEDO("Tuxedo Suit"),
    CALICO("Calico Patch"),
    TABBY("Tiger Tabby"),
    SIAMESE("Siamese Point"),
    GALAXY("Wonder Star"),
}

enum class BodyShape(val label: String, val widthScale: Float, val heightScale: Float) {
    SLEEK("Sleek Dasher", 0.94f, 1.04f),
    CHONK("Chonk Loaf", 1.22f, 0.92f),
    LANKY("Lanky Jumper", 0.88f, 1.15f),
    SMOL("Smol Bean", 0.85f, 0.85f),
}

enum class OutfitId(val label: String) {
    NONE("No Accessory"),
    CROWN("Wonder Crown"),
    GOGGLES("Aero Goggles"),
    SCARF("Hero Scarf"),
    FLOWER("Wonder Sprout"),
    CHEF_HAT("Chef Toque"),
    STAR_SHADES("Star Shades"),
}

@Keep
@IgnoreExtraProperties
data class CatProfile(
    @DocumentId val id: String = "",
    val name: String = "Mochi",
    val earType: String = EarType.CLASSIC.name,
    val tailType: String = TailType.PLUME.name,
    val furPattern: String = FurPattern.TABBY.name,
    val bodyShape: String = BodyShape.SLEEK.name,
    val primaryColorHex: String = "#FF9F1C",
    val secondaryColorHex: String = "#FFF8EC",
    val eyeColorHex: String = "#2EC4B6",
    val outfitId: String = OutfitId.CROWN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun earEnum(): EarType = enumValues<EarType>().firstOrNull { it.name == earType } ?: EarType.CLASSIC
    fun tailEnum(): TailType = enumValues<TailType>().firstOrNull { it.name == tailType } ?: TailType.PLUME
    fun furEnum(): FurPattern = enumValues<FurPattern>().firstOrNull { it.name == furPattern } ?: FurPattern.TABBY
    fun shapeEnum(): BodyShape = enumValues<BodyShape>().firstOrNull { it.name == bodyShape } ?: BodyShape.SLEEK
    fun outfitEnum(): OutfitId = enumValues<OutfitId>().firstOrNull { it.name == outfitId } ?: OutfitId.NONE

    fun toCreateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().take(30).ifEmpty { "Mochi" },
        "earType" to earEnum().name,
        "tailType" to tailEnum().name,
        "furPattern" to furEnum().name,
        "bodyShape" to shapeEnum().name,
        "primaryColorHex" to sanitizeHex(primaryColorHex, "#FF9F1C"),
        "secondaryColorHex" to sanitizeHex(secondaryColorHex, "#FFF8EC"),
        "eyeColorHex" to sanitizeHex(eyeColorHex, "#2EC4B6"),
        "outfitId" to outfitEnum().name,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "name" to name.trim().take(30).ifEmpty { "Mochi" },
        "earType" to earEnum().name,
        "tailType" to tailEnum().name,
        "furPattern" to furEnum().name,
        "bodyShape" to shapeEnum().name,
        "primaryColorHex" to sanitizeHex(primaryColorHex, "#FF9F1C"),
        "secondaryColorHex" to sanitizeHex(secondaryColorHex, "#FFF8EC"),
        "eyeColorHex" to sanitizeHex(eyeColorHex, "#2EC4B6"),
        "outfitId" to outfitEnum().name,
        "updatedAt" to FieldValue.serverTimestamp(),
    )

    fun serializeCompact(): String = listOf(
        name.replace("|", " ").replace(";", " ").take(20),
        earEnum().name,
        tailEnum().name,
        furEnum().name,
        shapeEnum().name,
        sanitizeHex(primaryColorHex, "#FF9F1C"),
        sanitizeHex(secondaryColorHex, "#FFF8EC"),
        sanitizeHex(eyeColorHex, "#2EC4B6"),
        outfitEnum().name,
    ).joinToString(";")

    companion object {
        private val HEX_REGEX = Regex("^#[0-9A-Fa-f]{6}$")

        fun sanitizeHex(hex: String, fallback: String): String =
            if (HEX_REGEX.matches(hex)) hex.uppercase() else fallback

        fun deserializeCompact(raw: String): CatProfile {
            val parts = raw.split(";")
            if (parts.size < 9) return CatProfile()
            return CatProfile(
                name = parts[0].ifBlank { "Cat" },
                earType = parts[1],
                tailType = parts[2],
                furPattern = parts[3],
                bodyShape = parts[4],
                primaryColorHex = sanitizeHex(parts[5], "#FF9F1C"),
                secondaryColorHex = sanitizeHex(parts[6], "#FFF8EC"),
                eyeColorHex = sanitizeHex(parts[7], "#2EC4B6"),
                outfitId = parts[8],
            )
        }

        val PRESET_CATS = listOf(
            CatProfile(
                id = "preset_mochi",
                name = "Mochi",
                earType = EarType.CLASSIC.name,
                tailType = TailType.PLUME.name,
                furPattern = FurPattern.TABBY.name,
                bodyShape = BodyShape.SLEEK.name,
                primaryColorHex = "#FF9F1C",
                secondaryColorHex = "#FFF3D1",
                eyeColorHex = "#2EC4B6",
                outfitId = OutfitId.CROWN.name,
            ),
            CatProfile(
                id = "preset_boba",
                name = "Boba",
                earType = EarType.FOLDED.name,
                tailType = TailType.BOBTAIL.name,
                furPattern = FurPattern.CALICO.name,
                bodyShape = BodyShape.CHONK.name,
                primaryColorHex = "#FFFFFF",
                secondaryColorHex = "#FF4D6D",
                eyeColorHex = "#3A86FF",
                outfitId = OutfitId.CHEF_HAT.name,
            ),
            CatProfile(
                id = "preset_nova",
                name = "Nova",
                earType = EarType.LYNX.name,
                tailType = TailType.BOLT.name,
                furPattern = FurPattern.GALAXY.name,
                bodyShape = BodyShape.LANKY.name,
                primaryColorHex = "#6C4AB6",
                secondaryColorHex = "#FFB703",
                eyeColorHex = "#06D6A0",
                outfitId = OutfitId.STAR_SHADES.name,
            ),
            CatProfile(
                id = "preset_yuzu",
                name = "Yuzu",
                earType = EarType.CURL.name,
                tailType = TailType.RINGED.name,
                furPattern = FurPattern.SIAMESE.name,
                bodyShape = BodyShape.SMOL.name,
                primaryColorHex = "#FFE5B4",
                secondaryColorHex = "#7A4E3B",
                eyeColorHex = "#FF4D6D",
                outfitId = OutfitId.FLOWER.name,
            ),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "WhiskerAce",
    val matchesPlayed: Long = 0L,
    val wins: Long = 0L,
    val totalCoins: Long = 0L,
    val trapKills: Long = 0L,
    val activeCatId: String = "starter_cat",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class StageId(val title: String, val subtitle: String) {
    YARN_MEADOW("Yarn Meadows", "Sunny pastel hills & bouncy trails"),
    NEON_PIPE_ROOFTOP("Pipe Rooftops", "Twilight skyline & snappy wall-jumps"),
    CLOUDY_MILKWAY("Cloudy Milkway", "High-altitude floating sky islands"),
}

enum class RoomStatus {
    WAITING,
    IN_GAME,
    CLOSED,
}

@Keep
@IgnoreExtraProperties
data class WifiRoom(
    @DocumentId val id: String = "",
    val hostUserId: String = "",
    val hostName: String = "",
    val roomCode: String = "",
    val hostIp: String = "",
    val tcpPort: Long = 0L,
    val udpPort: Long = 0L,
    val stageId: String = StageId.YARN_MEADOW.name,
    val status: String = RoomStatus.WAITING.name,
    val playerCount: Long = 1L,
    val maxPlayers: Long = 4L,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun stageEnum(): StageId = enumValues<StageId>().firstOrNull { it.name == stageId } ?: StageId.YARN_MEADOW
}
