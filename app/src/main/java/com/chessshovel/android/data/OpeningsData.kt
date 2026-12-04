package com.chessshovel.android.data

data class Opening(
    val id: String,
    val name: String,
    val eco: String,
    val moves: List<String>,
    val side: String = "w",    // who to follow: "w" or "b"
    val style: String = "normal",
)

// Core opening catalog — mirrors ChessShovel's openings.js ECO data (CC0 Lichess dataset)
val OPENINGS_CATALOG: List<Opening> = listOf(
    Opening("queens-gambit",        "Queen's Gambit",             "D06", listOf("d4","d5","c4")),
    Opening("queens-gambit-accepted","Queen's Gambit Accepted",   "D20", listOf("d4","d5","c4","dxc4")),
    Opening("queens-gambit-declined","Queen's Gambit Declined",   "D30", listOf("d4","d5","c4","e6")),
    Opening("kings-gambit",         "King's Gambit",              "C30", listOf("e4","e5","f4")),
    Opening("kings-gambit-accepted","King's Gambit Accepted",     "C33", listOf("e4","e5","f4","exf4")),
    Opening("sicilian",             "Sicilian Defense",           "B20", listOf("e4","c5")),
    Opening("sicilian-najdorf",     "Sicilian Najdorf",           "B90", listOf("e4","c5","Nf3","d6","d4","cxd4","Nxd4","Nf6","Nc3","a6")),
    Opening("sicilian-dragon",      "Sicilian Dragon",            "B70", listOf("e4","c5","Nf3","d6","d4","cxd4","Nxd4","Nf6","Nc3","g6")),
    Opening("french",               "French Defense",             "C00", listOf("e4","e6","d4","d5")),
    Opening("caro-kann",            "Caro-Kann Defense",          "B10", listOf("e4","c6","d4","d5")),
    Opening("pirc",                 "Pirc Defense",               "B07", listOf("e4","d6","d4","Nf6")),
    Opening("ruy-lopez",            "Ruy López (Spanish)",        "C60", listOf("e4","e5","Nf3","Nc6","Bb5")),
    Opening("italian",              "Italian Game",               "C50", listOf("e4","e5","Nf3","Nc6","Bc4")),
    Opening("scotch",               "Scotch Game",                "C44", listOf("e4","e5","Nf3","Nc6","d4")),
    Opening("four-knights",         "Four Knights Game",          "C46", listOf("e4","e5","Nf3","Nc6","Nc3","Nf6")),
    Opening("english",              "English Opening",            "A10", listOf("c4")),
    Opening("london",               "London System",              "D02", listOf("d4","d5","Nf3","Nf6","Bf4")),
    Opening("nimzo-indian",         "Nimzo-Indian Defense",       "E20", listOf("d4","Nf6","c4","e6","Nc3","Bb4")),
    Opening("kings-indian",         "King's Indian Defense",      "E60", listOf("d4","Nf6","c4","g6","Nc3","Bg7")),
    Opening("grunfeld",             "Grünfeld Defense",           "D80", listOf("d4","Nf6","c4","g6","Nc3","d5")),
    Opening("dutch",                "Dutch Defense",              "A80", listOf("d4","f5")),
    Opening("benko-gambit",         "Benko Gambit",               "A57", listOf("d4","Nf6","c4","c5","d5","b5")),
    Opening("budapest-gambit",      "Budapest Gambit",            "A51", listOf("d4","Nf6","c4","e5")),
    Opening("englund-gambit",       "Englund Gambit",             "A40", listOf("d4","e5","dxe5","Nc6"), side = "b"),
    Opening("alien-gambit",         "Alien Gambit",               "B15", listOf("e4","c6","d4","d5","Nd2","dxe4","Nxe4","Nf6","Ng5","h6","Nxf7"), side = "w"),
    Opening("kings-fianchetto",     "King's Fianchetto",          "A00", listOf("g3","Bg2","Nf3")),
    Opening("catalan",              "Catalan Opening",            "E00", listOf("d4","Nf6","c4","e6","g3")),
    Opening("slav",                 "Slav Defense",               "D10", listOf("d4","d5","c4","c6")),
    Opening("benoni",               "Modern Benoni",              "A60", listOf("d4","Nf6","c4","c5","d5","e6")),
    Opening("alekhine",             "Alekhine's Defense",         "B02", listOf("e4","Nf6")),
    Opening("scandinavian",         "Scandinavian Defense",       "B01", listOf("e4","d5")),
)

// Gambit book (from ChessShovel schema + Alien/Englund entries)
data class GambitEntry(
    val id: String,
    val name: String,
    val eco: String?,
    val moves: List<String>,
    val sideToPlay: String,
    val soundness: String,  // SOUND | DUBIOUS | REFUTED_BUT_PRACTICAL
    val idea: String,
    val traps: List<GambitTrap> = emptyList(),
)

data class GambitTrap(val name: String, val moves: List<String>, val why: String)

val GAMBITS_CATALOG: List<GambitEntry> = listOf(
    GambitEntry(
        id         = "kings-gambit",
        name       = "King's Gambit",
        eco        = "C30",
        moves      = listOf("e4","e5","f4"),
        sideToPlay = "w",
        soundness  = "DUBIOUS",
        idea       = "Sacrifice f4 pawn for rapid center+tempo development.",
    ),
    GambitEntry(
        id         = "queens-gambit",
        name       = "Queen's Gambit",
        eco        = "D06",
        moves      = listOf("d4","d5","c4"),
        sideToPlay = "w",
        soundness  = "SOUND",
        idea       = "Offer c4 to control the center with d4 without real material loss.",
    ),
    GambitEntry(
        id         = "englund-gambit",
        name       = "Englund Gambit",
        eco        = "A40",
        moves      = listOf("d4","e5","dxe5","Nc6","Nf3","Qe7","Bf4","Qb4+"),
        sideToPlay = "b",
        soundness  = "DUBIOUS",
        idea       = "Sac e5-pawn to swing Qb4+ at b2 and Bf4 with tempo.",
        traps = listOf(
            GambitTrap("Back-Rank Overload",
                listOf("Qb4+","Bd2","Qxb2","Bc3","Bb4","Qd2??","Bxc3","Qxc3","Qc1#"),
                "White tries to unpin and defend c3 with the queen, overloading it — c1 mate."),
            GambitTrap("Walk-the-Queen Trap",
                listOf("Qb4+","Bd2","Qxb2","Nc3!","Bb4","Rb1","Qa3","Nb5","Qa5","Bxb4","Nxb4","Qd2","Nc6","Qxa5","Nxa5","Nxc7+"),
                "6.Nc3 dodges pin, Rb1+Nb5 herds queen into awkward square — c7 fork wins a8-rook."),
        )
    ),
    GambitEntry(
        id         = "alien-gambit",
        name       = "Alien Gambit",
        eco        = null,
        moves      = listOf("e4","c6","d4","d5","Nd2","dxe4","Nxe4","Nf6","Ng5","h6","Nxf7"),
        sideToPlay = "w",
        soundness  = "REFUTED_BUT_PRACTICAL",
        idea       = "Nxf7 forks Qd8/Rh8, strips castling rights, dangerous dark-square attack for a minor piece.",
        traps = listOf(
            GambitTrap("The ...Bg4 Pin Blunder",
                listOf("Bg4??","Ne5+","Ke8"),
                "Pin on f3 misses knight fork on e5 — bishop lost with tempo."),
            GambitTrap("The Ke8 Retreat",
                listOf("Nd7","Bc4+","Ke8","Qd3","Nh4","Qg6#"),
                "Ke8 traps h8-rook, opens mating net via b1-h7/a2-g8 diagonals."),
            GambitTrap("The Greedy Central Queen",
                listOf("e6","Bd3","Qxd4??","Bg6+","Kxg6","Qxd4"),
                "Grabbing d4 vacates queen's defense of d-file — discovered check on b1-h7."),
            GambitTrap("The Premature Bxe5 Trade",
                listOf("e6","Bd3","Bd6","O-O","Kg8","Re1","Bxe5?","dxe5","Nd5","Qg4"),
                "Trading f6 knight opens d3-h7 diagonal + f-file — queen swings to g4/h5, unstoppable mate."),
        )
    ),
    GambitEntry(
        id         = "benko-gambit",
        name       = "Benko Gambit",
        eco        = "A57",
        moves      = listOf("d4","Nf6","c4","c5","d5","b5"),
        sideToPlay = "b",
        soundness  = "SOUND",
        idea       = "Sac b5 for long-term queenside pressure and open a/b files.",
    ),
    GambitEntry(
        id         = "budapest-gambit",
        name       = "Budapest Gambit",
        eco        = "A51",
        moves      = listOf("d4","Nf6","c4","e5"),
        sideToPlay = "b",
        soundness  = "DUBIOUS",
        idea       = "Sac e5 to disrupt White's center setup immediately.",
    ),
)
