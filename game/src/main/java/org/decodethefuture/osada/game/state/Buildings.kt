package org.decodethefuture.osada.game.state

enum class Category(val label: String) {
    ALL("Wszystkie"),
    RESOURCES("Surowce"),
    SCIENCE("Nauka"),
    DISCOVERY("Odkrywanie"),
    HOME("Osada"),
}

/** What one step costs: build (level 1) or an upgrade to the next level. */
data class Cost(val points: Int, val wood: Int, val stone: Int, val crystal: Int)

enum class Resource(val label: String) {
    POINTS("punkty"),
    WOOD("drewno"),
    STONE("kamień"),
    CRYSTAL("kryształ"),
}

/**
 * Every building stands at most once in the settlement and goes up in levels. [costs] holds the
 * price of each level: index 0 builds it, index 1 upgrades to level 2 and so on.
 */
enum class BuildingType(
    val title: String,
    val category: Category,
    val costs: List<Cost>,
    val inMenu: Boolean,
    val blurb: String,
) {
    SAWMILL(
        "Tartak", Category.RESOURCES,
        listOf(Cost(6, 6, 3, 0), Cost(9, 10, 6, 0), Cost(13, 16, 10, 1)),
        true, "Ścina drewno z okolicznego lasu.",
    ),
    QUARRY(
        "Kamieniołom", Category.RESOURCES,
        listOf(Cost(6, 8, 2, 0), Cost(9, 12, 5, 0), Cost(13, 18, 8, 1)),
        true, "Wydobywa kamień.",
    ),
    TOWER(
        "Wieża", Category.DISCOVERY,
        listOf(Cost(8, 10, 8, 0), Cost(12, 14, 12, 1), Cost(16, 20, 16, 2)),
        true, "Rozwiewa chmury wokół siebie. Wyższa wieża widzi dalej.",
    ),
    LIBRARY(
        "Biblioteka", Category.SCIENCE,
        listOf(Cost(10, 12, 10, 2), Cost(14, 16, 14, 3), Cost(18, 22, 18, 4)),
        true, "Uczeni zamieniają wiedzę w kryształy.",
    ),
    WORKSHOP(
        "Warsztat", Category.SCIENCE,
        listOf(Cost(8, 10, 6, 1), Cost(12, 14, 10, 2), Cost(16, 20, 14, 3)),
        true, "Lepsze narzędzia: cała osada produkuje szybciej.",
    ),
    HUT(
        "Chata", Category.HOME,
        listOf(Cost(4, 6, 2, 0), Cost(5, 8, 4, 0), Cost(8, 14, 8, 1)),
        true, "Dom mieszkańców. Szybciej odnawia punkty ruchu.",
    ),
    TOWN_HALL(
        "Ratusz", Category.HOME,
        listOf(Cost(0, 0, 0, 0)),
        false, "Serce osady. Daje odrobinę drewna i kamienia.",
    ),
    ;

    val maxLevel get() = costs.size

    /** Every building takes 2×2 tiles. */
    val size get() = 2
}

data class Placed(val type: BuildingType, val i: Int, val j: Int, val level: Int) {
    fun covers(ti: Int, tj: Int) = ti in i until i + type.size && tj in j until j + type.size
    val centerX get() = i - org.decodethefuture.osada.game.world.WorldMap.HALF + type.size / 2f
    val centerZ get() = j - org.decodethefuture.osada.game.world.WorldMap.HALF + type.size / 2f
}

/** How far a tower of [level] sees, in tiles. */
fun towerRadius(level: Int) = 9f + 3f * (level - 1)
