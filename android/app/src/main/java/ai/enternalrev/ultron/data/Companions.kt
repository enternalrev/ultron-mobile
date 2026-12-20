package ai.enternalrev.ultron.data

/**
 * The ten collectible companions that can float over the HUD. Each one has its
 * own palette, element and voice lines; [ai.enternalrev.ultron.ui.CompanionArt]
 * draws them procedurally on a Compose Canvas.
 */
data class CompanionSpec(
    val id: String,
    val name: String,
    val title: String,
    val element: String,
    val primary: Long,
    val secondary: Long,
    val accent: Long,
    val tagline: String,
    val lines: List<String>,
)

val COMPANIONS: List<CompanionSpec> = listOf(
    CompanionSpec(
        id = "pikachu", name = "Pikachu", title = "Static Spark", element = "ELECTRIC",
        primary = 0xFFF7D02C, secondary = 0xFFFFEE8A, accent = 0xFFE3350D,
        tagline = "Charges the HUD with every command.",
        lines = listOf("Pika pika!", "Pika!", "Chuuu!", "Pika-pi!"),
    ),
    CompanionSpec(
        id = "charmander", name = "Charmander", title = "Ember Tail", element = "FIRE",
        primary = 0xFFF08030, secondary = 0xFFFFD2A6, accent = 0xFFD9531E,
        tagline = "Keeps the forge warm and the timers lit.",
        lines = listOf("Char char!", "Charmander!", "Chaaar!"),
    ),
    CompanionSpec(
        id = "bulbasaur", name = "Bulbasaur", title = "Bulb Guardian", element = "GRASS",
        primary = 0xFF78C850, secondary = 0xFFC9F0B0, accent = 0xFF3E7A2E,
        tagline = "Quietly grows memories in the vault.",
        lines = listOf("Bulba!", "Saur saur!", "Bulbasaur!"),
    ),
    CompanionSpec(
        id = "squirtle", name = "Squirtle", title = "Tide Shell", element = "WATER",
        primary = 0xFF6890F0, secondary = 0xFFC4DCFF, accent = 0xFFB8862D,
        tagline = "Cool-headed under pressure.",
        lines = listOf("Squirtle!", "Squirt!", "Squirrr!"),
    ),
    CompanionSpec(
        id = "eevee", name = "Eevee", title = "Fluff Scout", element = "NORMAL",
        primary = 0xFFC8A060, secondary = 0xFFF5E6C8, accent = 0xFF7A5630,
        tagline = "Sniffs out the best answer in the room.",
        lines = listOf("Vee!", "Eevee!", "Eev-ee!"),
    ),
    CompanionSpec(
        id = "jigglypuff", name = "Jigglypuff", title = "Lullaby Star", element = "FAIRY",
        primary = 0xFFFFA8C8, secondary = 0xFFFFE0EC, accent = 0xFF3A7BD5,
        tagline = "Sings the HUD to sleep between tasks.",
        lines = listOf("Jiggly!", "Puff puff!", "Jigglypuff!"),
    ),
    CompanionSpec(
        id = "snorlax", name = "Snorlax", title = "Dream Tank", element = "SLEEP",
        primary = 0xFF2E4A62, secondary = 0xFFF2E2B8, accent = 0xFF7FA7A0,
        tagline = "Guards idle time with maximum comfort.",
        lines = listOf("Snooor…", "Lax…", "Snor… lax."),
    ),
    CompanionSpec(
        id = "gengar", name = "Gengar", title = "Shadow Trickster", element = "GHOST",
        primary = 0xFF7B62A3, secondary = 0xFFB79EE0, accent = 0xFFE63946,
        tagline = "Laughs at every firewall you meet.",
        lines = listOf("Gengar!", "Hehehe…", "Gen-gar!"),
    ),
    CompanionSpec(
        id = "psyduck", name = "Psyduck", title = "Confused Oracle", element = "PSYCHIC",
        primary = 0xFFF5D547, secondary = 0xFFFFF4B8, accent = 0xFFE8A33D,
        tagline = "Confused right up until the answer lands.",
        lines = listOf("Psy?", "Psyduck…", "Psy-psy!"),
    ),
    CompanionSpec(
        id = "charizard", name = "Charizard", title = "Blaze Sovereign", element = "DRAGON",
        primary = 0xFFF0702A, secondary = 0xFFFFC48A, accent = 0xFF3A9BA8,
        tagline = "Burns through heavy workloads.",
        lines = listOf("Charizard!", "Raaar!", "Char-char!"),
    ),
)

fun companionById(id: String): CompanionSpec =
    COMPANIONS.firstOrNull { it.id == id } ?: COMPANIONS.first()
