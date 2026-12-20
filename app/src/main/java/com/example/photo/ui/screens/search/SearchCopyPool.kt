package com.example.photo.ui.screens.search

import kotlin.random.Random

data class SearchStageCopy(
    val mainLine: String,
    val subLabel: String
)

/**
 * 18-vibe + default randomized micro-copy pool across all 7 Smart Search progress stages
 * (`0..15`, `16..35`, `36..55`, `56..75`, `76..92`, `93..99`, `100`).
 */
object SearchCopyPool {

    private val stage0To15 = listOf(
        SearchStageCopy("Waking up the search engine...", "Preparing index"),
        SearchStageCopy("Let's see what you hid in here...", "Opening index"),
        SearchStageCopy("Indexing query...", "Initializing"),
        SearchStageCopy("Searching privately on your device...", "Zero-cloud"),
        SearchStageCopy("Chalo dhoondhna shuru karte hain...", "Starting scan"),
        SearchStageCopy("Initializing local neural index...", "Booting engine"),
        SearchStageCopy("Starting...", "Index"),
        SearchStageCopy("Picking up the scent...", "Following clues"),
        SearchStageCopy("Opening your photo shelves...", "Starting up"),
        SearchStageCopy("Locking onto your keyword...", "Launch"),
        SearchStageCopy("Rewinding through your timeline...", "Starting up"),
        SearchStageCopy("Okay, let's decode your screenshot hoard...", "Scanning"),
        SearchStageCopy("Mapping your local galaxy...", "Launching"),
        SearchStageCopy("Slipping quietly into your vault...", "Zero-trace scan"),
        SearchStageCopy("Preheating the search engine...", "Warming up"),
        SearchStageCopy("Opening the aperture on your library...", "Initializing"),
        SearchStageCopy("Pinning your clue to the board...", "Case opened"),
        SearchStageCopy("Dropping the needle on your library...", "Cueing up"),
        SearchStageCopy("Press Start — entering the gallery...", "Loading level")
    )

    private val stage16To35 = listOf(
        SearchStageCopy("Scanning OCR text inside screenshots...", "Reading embedded text"),
        SearchStageCopy("Peeking inside your screenshots...", "Scanning OCR"),
        SearchStageCopy("Scanning text layers...", "OCR pass"),
        SearchStageCopy("Checking every word in your screenshots...", "Local OCR"),
        SearchStageCopy("Screenshots ke andar jhaank rahe hain...", "Reading OCR"),
        SearchStageCopy("Decrypting text layers in images...", "OCR scan"),
        SearchStageCopy("Reading text...", "OCR"),
        SearchStageCopy("Flipping through hidden clues...", "OCR scan"),
        SearchStageCopy("Scanning titles, notes & text...", "Reading pages"),
        SearchStageCopy("Blazing through OCR text...", "Fast scan"),
        SearchStageCopy("Checking old screenshots & saved moments...", "OCR scan"),
        SearchStageCopy("Reading every tiny font you zoomed into...", "OCR pass"),
        SearchStageCopy("Scanning distant text clusters...", "OCR sweep"),
        SearchStageCopy("Decoding hidden text in the shadows...", "OCR pass"),
        SearchStageCopy("Scanning ingredients across your screenshots...", "OCR prep"),
        SearchStageCopy("Scanning fine details & embedded text...", "OCR exposure"),
        SearchStageCopy("Dusting screenshots for hidden text...", "OCR sweep"),
        SearchStageCopy("Reading the liner notes & text...", "OCR scan"),
        SearchStageCopy("Decoding hidden scroll text...", "OCR scan")
    )

    private val stage36To55 = listOf(
        SearchStageCopy("Looking deeper into concepts & objects...", "Checking visual context"),
        SearchStageCopy("Reading the fine print so you don't have to...", "Analyzing text"),
        SearchStageCopy("Mapping visual concepts...", "Semantic pass"),
        SearchStageCopy("Spotting objects, themes & details...", "Visual scan"),
        SearchStageCopy("Chhote se chhota text bhi padh rahe hain...", "Deep scan"),
        SearchStageCopy("Scanning visual signatures & glyphs...", "Vision pass"),
        SearchStageCopy("Understanding...", "Concepts"),
        SearchStageCopy("Wait — something looks interesting here...", "Spotting patterns"),
        SearchStageCopy("Checking the archives by topic...", "Visual lookup"),
        SearchStageCopy("Cross-checking visual hits...", "Turbo pass"),
        SearchStageCopy("Spotting familiar words & scenes...", "Memory pass"),
        SearchStageCopy("Finding needles in a 6,000-photo haystack...", "Deep search"),
        SearchStageCopy("Aligning visual constellations...", "Concept match"),
        SearchStageCopy("Tracking down every visual clue...", "Concept scan"),
        SearchStageCopy("Tasting every concept & tag...", "Deep match"),
        SearchStageCopy("Bringing hidden concepts into frame...", "Auto-focus"),
        SearchStageCopy("Drawing red strings between clues...", "Linking concepts"),
        SearchStageCopy("Listening for the right visual vibe...", "Concept match"),
        SearchStageCopy("Scanning the map for rare drops...", "Visual pass")
    )

    private val stage56To75 = listOf(
        SearchStageCopy("Connecting the dots across your tags...", "Matching categories"),
        SearchStageCopy("Ooh, found a few promising clues...", "Matching tags"),
        SearchStageCopy("Cross-referencing tags...", "Matching"),
        SearchStageCopy("Connecting dates, folders & tags...", "Deep match"),
        SearchStageCopy("Kuch solid matches mil rahe hain!", "Matching tags"),
        SearchStageCopy("Triangulating exact concept matches...", "Linking nodes"),
        SearchStageCopy("Matching...", "Tags"),
        SearchStageCopy("Getting warmer! Narrowing it down...", "Filtering matches"),
        SearchStageCopy("Gathering the closest matches together...", "Stacking results"),
        SearchStageCopy("Stacking the strongest matches...", "Filtering"),
        SearchStageCopy("Pulling the right dates together...", "Matching tags"),
        SearchStageCopy("Wait, I actually remember seeing this...", "Matching"),
        SearchStageCopy("Locking onto the brightest signals...", "Deep filter"),
        SearchStageCopy("Separating decoys from exact hits...", "Precision filter"),
        SearchStageCopy("Skimming off the close-but-not-quite hits...", "Filtering"),
        SearchStageCopy("Comparing tags across every shot...", "Matching"),
        SearchStageCopy("Narrowing down the prime suspects...", "Filtering"),
        SearchStageCopy("Syncing up the closest tracks...", "Mixing tags"),
        SearchStageCopy("Combo multiplier active! Finding matches...", "Deep match")
    )

    private val stage76To92 = listOf(
        SearchStageCopy("Almost there... picking the best matches", "Ranking relevance"),
        SearchStageCopy("Almost got it — sorting the best ones first!", "Ranking results"),
        SearchStageCopy("Almost there — refining order...", "Relevance"),
        SearchStageCopy("Almost there — bringing top matches up...", "Sorting"),
        SearchStageCopy("Bas thoda aur... best wale upar la rahe hain", "Sorting results"),
        SearchStageCopy("Calibrating top relevance scores...", "Ranking"),
        SearchStageCopy("Almost there...", "Ranking"),
        SearchStageCopy("Right around the corner...", "Ranking top picks"),
        SearchStageCopy("Almost there — placing favorites on top", "Sorting order"),
        SearchStageCopy("Almost through — top hits coming up!", "Ranking"),
        SearchStageCopy("Almost back to that exact moment...", "Sorting order"),
        SearchStageCopy("Almost there — ditching the blurry decoy hits", "Filtering"),
        SearchStageCopy("Almost in orbit — ranking closest hits", "Sorting"),
        SearchStageCopy("Almost in position — top hits locked", "Ranking"),
        SearchStageCopy("Almost ready — plating the best matches", "Sorting"),
        SearchStageCopy("Almost in sharp focus...", "Ranking"),
        SearchStageCopy("Almost cracked the case...", "Ranking hits"),
        SearchStageCopy("Almost at the beat drop...", "Ranking"),
        SearchStageCopy("Final boss ahead — top results incoming...", "Sorting")
    )

    private val stage93To99 = listOf(
        SearchStageCopy("Finalizing your sharpest results...", "Polishing grid"),
        SearchStageCopy("Just a tiny polish...", "Finalizing"),
        SearchStageCopy("Preparing grid...", "Rendering"),
        SearchStageCopy("Locking in the cleanest results...", "Finishing"),
        SearchStageCopy("Final touch de rahe hain...", "Polishing"),
        SearchStageCopy("Locking on target frames...", "Rendering"),
        SearchStageCopy("Finalizing...", "Polish"),
        SearchStageCopy("Dusting off the best find...", "Finalizing"),
        SearchStageCopy("Neatly arranging your grid...", "Finishing"),
        SearchStageCopy("Snapping results into place...", "Rendering"),
        SearchStageCopy("Bringing it into focus...", "Polishing"),
        SearchStageCopy("Making it look effortless...", "Finalizing"),
        SearchStageCopy("Stabilizing your view...", "Rendering"),
        SearchStageCopy("Delivering cleanly...", "Finalizing"),
        SearchStageCopy("Adding the final garnish...", "Polishing"),
        SearchStageCopy("Developing the cleanest grid...", "Rendering"),
        SearchStageCopy("Wrapping up the evidence...", "Finalizing"),
        SearchStageCopy("Tuning the final fade-in...", "Polishing"),
        SearchStageCopy("Collecting the loot...", "Rendering")
    )

    private val stage100 = listOf(
        SearchStageCopy("Found it!", "Ready"),
        SearchStageCopy("Ta-da! Here's what I found.", "Ready"),
        SearchStageCopy("Done", "Ready"),
        SearchStageCopy("Found right on your device!", "Complete"),
        SearchStageCopy("Mil gaya! Yeh rahe results.", "Ready"),
        SearchStageCopy("Target acquired.", "Online"),
        SearchStageCopy("Ready!", "Done"),
        SearchStageCopy("Bingo! Found it.", "Ready"),
        SearchStageCopy("All set for you.", "Done"),
        SearchStageCopy("Here you go!", "Live"),
        SearchStageCopy("There it is!", "Ready"),
        SearchStageCopy("Nailed it.", "Done"),
        SearchStageCopy("Signal clear.", "Live"),
        SearchStageCopy("Mission complete.", "Ready"),
        SearchStageCopy("Served fresh!", "Done"),
        SearchStageCopy("Crystal clear.", "Live"),
        SearchStageCopy("Case closed!", "Ready"),
        SearchStageCopy("Right on beat!", "Live"),
        SearchStageCopy("Level cleared!", "Done")
    )

    private val allStages = listOf(
        stage0To15,
        stage16To35,
        stage36To55,
        stage56To75,
        stage76To92,
        stage93To99,
        stage100
    )

    @Volatile
    private var lastStageIndices: IntArray = IntArray(allStages.size) { -1 }

    /**
     * Picks one fresh random copy per progress stage while avoiding back-to-back repeats per stage.
     */
    fun generateSessionCopy(
        previousMap: Map<Int, SearchStageCopy>? = null,
        random: Random = Random.Default
    ): Map<Int, SearchStageCopy> {
        val nextMap = LinkedHashMap<Int, SearchStageCopy>(allStages.size)
        val prevIdxCopy = lastStageIndices.copyOf()
        for (stageIdx in allStages.indices) {
            val pool = allStages[stageIdx]
            val prevCopy = previousMap?.get(stageIdx)
            val prevIdx = prevIdxCopy[stageIdx]
            val chosenIdx = if (pool.size <= 1) {
                0
            } else {
                generateSequence { random.nextInt(pool.size) }
                    .firstOrNull { candidate ->
                        candidate != prevIdx && (prevCopy == null || pool[candidate] != prevCopy)
                    } ?: 0
            }
            prevIdxCopy[stageIdx] = chosenIdx
            nextMap[stageIdx] = pool[chosenIdx]
        }
        lastStageIndices = prevIdxCopy
        return nextMap
    }

    fun stageIndexForProgress(progressPercent: Int): Int = when (progressPercent) {
        in 0..15 -> 0
        in 16..35 -> 1
        in 36..55 -> 2
        in 56..75 -> 3
        in 76..92 -> 4
        in 93..99 -> 5
        else -> 6
    }

    fun getForProgress(
        progressPercent: Int,
        sessionMap: Map<Int, SearchStageCopy>
    ): SearchStageCopy {
        val key = stageIndexForProgress(progressPercent.coerceIn(0, 100))
        return sessionMap[key] ?: allStages[key].first()
    }
}
