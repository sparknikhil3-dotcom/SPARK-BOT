package com.nik.spark.creator

/** Offline story generator. Each story is assembled fresh from genre kits. */
object StoryTeller {
    private class Kit(
        val label: String,
        val openers: List<String>,
        val heroes: List<String>,
        val places: List<String>,
        val problems: List<String>,
        val turns: List<String>,
        val endings: List<String>
    )

    private val kits = mapOf(
        "kids" to Kit("kids",
            listOf("Once upon a time", "Long ago"),
            listOf("a little rabbit named Chintu", "a curious parrot called Mithu", "a tiny ant named Tiku"),
            listOf("a big green forest", "a busy village market", "a sunny riverbank"),
            listOf("lost the way home", "found a friend stuck in a deep hole", "wanted the biggest mango on the tallest tree"),
            listOf("instead of giving up, asked the other animals for help, and everyone worked together",
                "remembered that patience is a superpower and waited for the right moment"),
            listOf("And so everyone learned that kindness always comes back to you.",
                "The moral of the story: teamwork turns big problems into small ones.")),
        "horror" to Kit("horror",
            listOf("It was a moonless night", "The clock had just struck midnight"),
            listOf("a night-shift guard named Ravi", "a young photographer", "a lonely truck driver"),
            listOf("an abandoned hospital on the highway", "an old haveli at the edge of the village", "a silent railway station"),
            listOf("heard footsteps where no one should be", "saw a photo of himself that he never took", "noticed the mirror showed the room empty"),
            listOf("he followed the sound down a long corridor, and the lights died one by one",
                "a cold hand touched his shoulder, and a voice whispered his name"),
            listOf("When the sun rose, the place was locked and dusty, as if no one had entered for fifty years.",
                "He ran and never looked back. But the footsteps still follow him on quiet nights.")),
        "mystery" to Kit("mystery",
            listOf("On a rainy Monday morning", "The city was still asleep when"),
            listOf("detective Meera", "a sharp-eyed college student named Arjun", "an old retired inspector"),
            listOf("a crowded jewellery shop", "a quiet tech office", "a luxury train to the mountains"),
            listOf("discovered that a priceless necklace had vanished from a locked room",
                "found a coded note hidden inside a library book",
                "realised a passenger had disappeared between two stations"),
            listOf("a tiny clue, a fresh muddy footprint, pointed to the person no one suspected",
                "the code was just the dates of a calendar, and they spelled out a name"),
            listOf("The culprit confessed, and the case was closed with a smile.",
                "And the truth, as always, was hiding in plain sight.")),
        "motivation" to Kit("motivation",
            listOf("There was once", "In a small town lived"),
            listOf("a boy who failed his exam three times", "a girl who wanted to run a marathon", "a tea seller with a big dream"),
            listOf("a tiny rented room", "a dusty village ground", "a busy roadside stall"),
            listOf("was told by everyone that it was impossible", "had no money and no support", "kept falling on the very first step"),
            listOf("every single morning, he chose to try one more time, a little better than yesterday",
                "she wrote her goal on the wall and worked on it for just one hour every day"),
            listOf("Years later, the same people who laughed came to ask for advice. Small steps, done daily, build big lives.",
                "Remember, Nik: you don't have to be great to start, but you have to start to be great.")),
        "fantasy" to Kit("fantasy",
            listOf("In a kingdom beyond the clouds", "Long before maps were drawn"),
            listOf("a young blacksmith", "a forgotten princess", "a talking fox with silver eyes"),
            listOf("a floating city of crystal towers", "an enchanted forest where trees sing", "a mountain guarded by a sleeping dragon"),
            listOf("found a glowing sword that no one else could lift", "learned the kingdom's magic was fading", "woke the dragon by accident"),
            listOf("by listening instead of fighting, discovered the dragon was only protecting its last egg",
                "found that the true magic lived in the courage of ordinary people"),
            listOf("The kingdom glowed again, and a new legend was born.",
                "And from that day, the dragon and the kingdom were friends forever.")),
        "scifi" to Kit("sci-fi",
            listOf("In the year 2150", "Aboard a research ship near Saturn"),
            listOf("a robot named Unit Seven", "engineer Kavya", "an AI that had just become self-aware"),
            listOf("a space station orbiting a dying star", "a city on Mars under a glass dome", "a submarine lab under Europa's ice"),
            listOf("received a signal from a planet that should not exist", "found the oxygen system failing with no backup", "discovered a message from its own future"),
            listOf("by combining human imagination with machine precision, they rebuilt the system in record time",
                "the signal turned out to be a map, leading to a hidden home for humanity"),
            listOf("And humanity took its next giant leap among the stars.",
                "Somewhere in the dark, the signal kept repeating: you are not alone.")),
        "comedy" to Kit("comedy",
            listOf("One fine morning", "On the busiest day of the year"),
            listOf("a very confident uncle", "a lazy cat named Biscuit", "a newly hired office assistant"),
            listOf("a family wedding", "a fancy hotel", "a crowded office party"),
            listOf("mixed up the wedding cake with a stack of pillows", "tried to impress everyone by cooking for the first time", "pressed reply-all on a very silly email"),
            listOf("everything went wrong in the funniest possible way, and the guests couldn't stop laughing",
                "he tried to fix it, and made it three times worse"),
            listOf("In the end it became the best party anyone remembered. Sometimes chaos is the secret ingredient!",
                "And that's why nobody lets him near the kitchen anymore.")),
        "bedtime" to Kit("bedtime",
            listOf("Close your eyes and imagine", "Softly, under a sky full of stars"),
            listOf("a sleepy little cloud", "a gentle elephant named Moti", "a firefly who loved the moon"),
            listOf("a quiet lake", "a valley of soft grass", "a cosy village by the sea"),
            listOf("wanted to find the perfect place to rest", "was counting the stars one by one", "followed the moonlight across the hills"),
            listOf("the wind sang a slow, calm song, and everything became peaceful and warm",
                "the stars whispered goodnight, one by one"),
            listOf("And slowly, slowly, everyone drifted into a deep and happy sleep. Goodnight.",
                "The world was calm, safe and quiet. Sweet dreams."))
    )

    fun genres(): Set<String> = kits.keys

    fun tell(genre: String?): String {
        val key = genre?.takeIf { kits.containsKey(it) } ?: kits.keys.random()
        val k = kits.getValue(key)
        return "Here's a ${k.label} story. ${k.openers.random()}, there was ${k.heroes.random()} near ${k.places.random()}. " +
            "One day, our hero ${k.problems.random()}. Then, ${k.turns.random()}. ${k.endings.random()}"
    }
}
