package com.example.photo.engine.intelligence

import com.example.photo.model.CategoryItem
import java.util.Locale

/**
 * Concept relationship node representing parent, children, and associative links.
 */
data class TaxonomyNode(
    val canonicalName: String,
    val parent: String?,
    val children: List<String> = emptyList(),
    val related: List<String> = emptyList(),
    val triggerKeywords: Set<String> = emptySet()
)

/**
 * Bounded semantic concept taxonomy for normalizing, categorizing, and relating concepts.
 */
object ConceptTaxonomy {

    private val NODES = mapOf(
        // 1. Finance & Transactions
        "Finance" to TaxonomyNode(
            canonicalName = "Finance",
            parent = null,
            children = listOf("Payment", "UPI", "Banking", "Cryptocurrency", "Bills & Invoices", "Investments"),
            related = listOf("Shopping", "Commerce"),
            triggerKeywords = setOf("finance", "financial", "money", "rupees", "inr", "currency", "bank", "account")
        ),
        "Payment" to TaxonomyNode(
            canonicalName = "Payment",
            parent = "Finance",
            children = listOf("UPI", "Card Payment", "Digital Wallet"),
            related = listOf("Bills & Invoices", "Receipts"),
            triggerKeywords = setOf("paid", "payment", "transaction", "transferred", "successful", "debited", "credited", "utr")
        ),
        "UPI" to TaxonomyNode(
            canonicalName = "UPI",
            parent = "Payment",
            children = emptyList(),
            related = listOf("Banking", "Digital Payment"),
            triggerKeywords = setOf(
                "upi", "upi id", "upi ref", "utr", "vpa",
                "gpay", "phonepe", "paytm", "bhim",
                "@ok", "@ybl", "@paytm", "@ibl",
                "okaxis", "okhdfcbank", "oksbi", "okicici"
            )
        ),
        "Banking" to TaxonomyNode(
            canonicalName = "Banking",
            parent = "Finance",
            children = emptyList(),
            related = listOf("Payment", "Statements"),
            triggerKeywords = setOf("bank", "sbi", "hdfc", "icici", "axis", "passbook", "statement", "ifsc", "neft", "rtgs", "imps", "balance")
        ),

        // 2. Development & Technology
        "Development" to TaxonomyNode(
            canonicalName = "Development",
            parent = null,
            children = listOf("Android Development", "Web Development", "Programming", "DevOps & Cloud", "Databases"),
            related = listOf("Troubleshooting", "Technology"),
            triggerKeywords = setOf("code", "programming", "developer", "development", "software", "syntax", "git", "github")
        ),
        "Android Development" to TaxonomyNode(
            canonicalName = "Android Development",
            parent = "Development",
            children = emptyList(),
            related = listOf("Programming", "Mobile Development"),
            triggerKeywords = setOf("android", "kotlin", "compose", "composable", "jetpack", "activity", "gradle", "apk", "adb")
        ),
        "Web Development" to TaxonomyNode(
            canonicalName = "Web Development",
            parent = "Development",
            children = emptyList(),
            related = listOf("UI Design", "Frontend"),
            triggerKeywords = setOf("html", "css", "javascript", "typescript", "react", "vue", "angular", "node", "frontend", "backend")
        ),
        "Programming" to TaxonomyNode(
            canonicalName = "Programming",
            parent = "Development",
            children = emptyList(),
            related = listOf("Algorithms", "Computer Science"),
            triggerKeywords = setOf("python", "java", "c++", "golang", "rust", "function", "class", "algorithm", "variable")
        ),

        // 3. Troubleshooting & Errors
        "Troubleshooting" to TaxonomyNode(
            canonicalName = "Troubleshooting",
            parent = null,
            children = listOf("Errors & Exceptions", "Stack Traces", "Terminal & CLI", "Bug Reports"),
            related = listOf("Development"),
            triggerKeywords = setOf("error", "exception", "bug", "issue", "failure", "troubleshoot", "debug", "crash")
        ),
        "Errors & Exceptions" to TaxonomyNode(
            canonicalName = "Errors & Exceptions",
            parent = "Troubleshooting",
            children = emptyList(),
            related = listOf("Stack Traces"),
            triggerKeywords = setOf("nullpointerexception", "outofmemory", "fatal", "runtimeerror", "syntaxerror", "typeerror", "404", "500")
        ),
        "Terminal & CLI" to TaxonomyNode(
            canonicalName = "Terminal & CLI",
            parent = "Troubleshooting",
            children = emptyList(),
            related = listOf("DevOps & Cloud"),
            triggerKeywords = setOf("bash", "zsh", "cmd", "powershell", "terminal", "command line", "exit code", "stdout", "stderr")
        ),

        // 4. Education & Study Notes
        "Education" to TaxonomyNode(
            canonicalName = "Education",
            parent = null,
            children = listOf("Study Notes", "Academics", "Exams & Syllabi", "Research & Science"),
            related = listOf("Documentation", "Books"),
            triggerKeywords = setOf("study", "education", "lecture", "student", "course", "syllabus", "exam", "school", "university", "college")
        ),
        "Study Notes" to TaxonomyNode(
            canonicalName = "Study Notes",
            parent = "Education",
            children = emptyList(),
            related = listOf("Academics"),
            triggerKeywords = setOf("notes", "formula", "chapter", "definition", "theorem", "marginal costing", "accounting lecture", "equation")
        ),

        // 5. Shopping & Products
        "Shopping" to TaxonomyNode(
            canonicalName = "Shopping",
            parent = null,
            children = listOf("E-Commerce & Orders", "Products & Reviews", "Wishlist"),
            related = listOf("Finance"),
            triggerKeywords = setOf("shopping", "product", "buy", "cart", "order", "price", "delivery", "store", "deal", "discount")
        ),
        "E-Commerce & Orders" to TaxonomyNode(
            canonicalName = "E-Commerce & Orders",
            parent = "Shopping",
            children = emptyList(),
            related = listOf("Receipts"),
            triggerKeywords = setOf("amazon", "flipkart", "myntra", "add to cart", "buy now", "order placed", "shipped", "tracking")
        ),

        // 6. Travel & Navigation
        "Travel" to TaxonomyNode(
            canonicalName = "Travel",
            parent = null,
            children = listOf("Tickets & Bookings", "Maps & Navigation"),
            related = listOf("Lifestyle"),
            triggerKeywords = setOf("travel", "trip", "journey", "vacation", "hotel", "destination")
        ),
        "Tickets & Bookings" to TaxonomyNode(
            canonicalName = "Tickets & Bookings",
            parent = "Travel",
            children = emptyList(),
            related = listOf("Receipts"),
            triggerKeywords = setOf("flight", "airline", "train", "pnr", "boarding pass", "irctc", "seat", "gate", "departure", "arrival")
        ),
        "Maps & Navigation" to TaxonomyNode(
            canonicalName = "Maps & Navigation",
            parent = "Travel",
            children = emptyList(),
            related = listOf("Locations"),
            triggerKeywords = setOf("google maps", "directions", "navigation", "routes", "traffic", "km away", "min away")
        ),

        // 7. Social Media & Communication
        "Social Media" to TaxonomyNode(
            canonicalName = "Social Media",
            parent = null,
            children = listOf("Chat & Messaging", "Posts & Feeds", "Memes"),
            related = listOf("Entertainment"),
            triggerKeywords = setOf("social media", "post", "feed", "profile", "timeline", "share")
        ),
        "Chat & Messaging" to TaxonomyNode(
            canonicalName = "Chat & Messaging",
            parent = "Social Media",
            children = emptyList(),
            related = listOf("Communication"),
            triggerKeywords = setOf("whatsapp", "telegram", "discord", "chat", "message", "typing", "delivered", "seen", "online")
        ),
        "Memes" to TaxonomyNode(
            canonicalName = "Memes",
            parent = "Social Media",
            children = emptyList(),
            related = listOf("Entertainment"),
            triggerKeywords = setOf("meme", "funny", "humor", "joke", "viral")
        )
    )

    // Normalization dictionary for common variants
    private val NORMALIZATION_DICT = mapOf(
        "upi" to "UPI",
        "upi payment" to "UPI",
        "upi transaction" to "UPI",
        "payment via upi" to "UPI",
        "bhim" to "UPI",
        "gpay" to "UPI",
        "phonepe" to "UPI",
        "paytm" to "UPI",
        "transaction" to "Payment",
        "payment successful" to "Payment",
        "bank transfer" to "Banking",
        "kotlin" to "Android Development",
        "kotlin compose" to "Android Development",
        "jetpack compose" to "Android Development",
        "android compose" to "Android Development",
        "stack trace" to "Errors & Exceptions",
        "nullpointerexception" to "Errors & Exceptions",
        "terminal" to "Terminal & CLI",
        "command prompt" to "Terminal & CLI",
        "powershell" to "Terminal & CLI",
        "marginal costing" to "Study Notes",
        "study notes" to "Study Notes",
        "exam prep" to "Education",
        "add to cart" to "E-Commerce & Orders",
        "amazon order" to "E-Commerce & Orders",
        "flipkart order" to "E-Commerce & Orders",
        "boarding pass" to "Tickets & Bookings",
        "flight ticket" to "Tickets & Bookings",
        "google maps" to "Maps & Navigation"
    )

    /**
     * Lightweight offline synonym/domain-signal expansions for search tokens
     * (used to match real-world OCR artifacts alongside canonical categories & concepts).
     */
    private val SEARCH_SYNONYM_MAP: Map<String, List<String>> = mapOf(
        "upi" to listOf("@ok", "@ybl", "@paytm", "@ibl", "upi id", "upi ref", "bhim", "gpay", "phonepe", "paytm", "vpa", "utr"),
        "payment" to listOf("upi", "utr", "transaction", "debited", "credited", "gpay", "phonepe", "paytm", "paid"),
        "paid" to listOf("upi", "payment", "transaction", "utr", "gpay", "phonepe", "paytm"),
        "bank" to listOf("sbi", "hdfc", "icici", "axis", "ifsc", "neft", "rtgs", "imps", "statement", "passbook"),
        "banking" to listOf("bank", "sbi", "hdfc", "icici", "axis", "ifsc", "neft", "rtgs", "imps", "statement"),
        "sbi" to listOf("state bank", "oksbi", "@oksbi"),
        "hdfc" to listOf("okhdfcbank", "hdfc bank"),
        "icici" to listOf("okicici", "icici bank"),
        "axis" to listOf("okaxis", "axis bank"),
        "receipt" to listOf("invoice", "bill", "total", "subtotal", "gst", "tax"),
        "bill" to listOf("invoice", "receipt", "due", "total", "electricity", "recharge"),
        "invoice" to listOf("receipt", "bill", "gst", "total"),
        "ticket" to listOf("pnr", "boarding pass", "irctc", "flight", "train", "seat", "gate", "booking"),
        "flight" to listOf("airline", "boarding pass", "pnr", "airport", "terminal"),
        "train" to listOf("irctc", "pnr", "railway", "coach", "berth"),
        "order" to listOf("amazon", "flipkart", "myntra", "order placed", "shipped", "tracking", "delivery"),
        "code" to listOf("kotlin", "java", "python", "function", "class", "error", "exception", "git"),
        "error" to listOf("exception", "stack trace", "fatal", "failed", "crash", "traceback")
    )

    fun getQuerySynonymExpansions(term: String): List<String> {
        val key = term.trim().lowercase(Locale.ROOT)
        return SEARCH_SYNONYM_MAP[key].orEmpty()
    }

    /**
     * Normalizes a raw string or variant into a canonical concept name.
     */
    fun normalizeConceptName(raw: String): String {
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        NORMALIZATION_DICT[trimmed]?.let { return it }

        // Match against taxonomy canonical keys
        for (key in NODES.keys) {
            if (trimmed == key.lowercase(Locale.ROOT)) {
                return key
            }
        }

        // Return title-cased clean string
        return raw.trim().split(" ").joinToString(" ") { it.replaceFirstChar { char -> char.uppercase() } }
    }

    /**
     * Resolves the parent concept in the taxonomy tree.
     */
    fun getParentConcept(conceptName: String): String? {
        val canonical = normalizeConceptName(conceptName)
        return NODES[canonical]?.parent
    }

    /**
     * Retrieves closely related concepts for multi-label representation.
     */
    fun getRelatedConcepts(conceptName: String): List<String> {
        val canonical = normalizeConceptName(conceptName)
        val node = NODES[canonical] ?: return emptyList()
        val related = mutableListOf<String>()
        node.parent?.let { related.add(it) }
        related.addAll(node.children)
        related.addAll(node.related)
        return related.distinct().filter { it != canonical }
    }

    /**
     * Checks if two concept names are semantically equivalent or hierarchically related.
     */
    fun areRelated(concept1: String, concept2: String): Boolean {
        val c1 = normalizeConceptName(concept1)
        val c2 = normalizeConceptName(concept2)
        if (c1.equals(c2, ignoreCase = true)) return true

        // Direct parent/child relationship
        if (getParentConcept(c1)?.equals(c2, ignoreCase = true) == true) return true
        if (getParentConcept(c2)?.equals(c1, ignoreCase = true) == true) return true

        // Share common parent
        val p1 = getParentConcept(c1)
        val p2 = getParentConcept(c2)
        if (p1 != null && p2 != null && p1.equals(p2, ignoreCase = true)) return true

        // Check if either is in the other's related concepts
        if (getRelatedConcepts(c1).any { it.equals(c2, ignoreCase = true) }) return true
        if (getRelatedConcepts(c2).any { it.equals(c1, ignoreCase = true) }) return true

        return false
    }

    /**
     * Finds the best matching existing category for a given concept candidate.
     * Returns matching CategoryItem or null if no appropriate category exists.
     */
    fun findMatchingCategory(candidateConcept: String, existingCategories: List<CategoryItem>): CategoryItem? {
        val normCandidate = normalizeConceptName(candidateConcept)

        // 1. Exact canonical name match (case-insensitive)
        val exactMatch = existingCategories.find { 
            it.name.trim().equals(candidateConcept.trim(), ignoreCase = true) ||
            normalizeConceptName(it.name).equals(normCandidate, ignoreCase = true)
        }
        if (exactMatch != null) return exactMatch

        // 2. Specific Child to Parent match (e.g. candidate "UPI" matches existing "Payment" or "Finance")
        var currentParent = getParentConcept(normCandidate)
        while (currentParent != null) {
            val parentMatch = existingCategories.find {
                it.name.trim().equals(currentParent, ignoreCase = true) ||
                normalizeConceptName(it.name).equals(currentParent, ignoreCase = true)
            }
            if (parentMatch != null) return parentMatch
            currentParent = getParentConcept(currentParent)
        }

        // 3. Related concepts match
        val relatedMatch = existingCategories.find { areRelated(it.name, normCandidate) }
        if (relatedMatch != null) return relatedMatch

        return null
    }

    /**
     * Matches raw text tokens against taxonomy triggers to discover candidate concepts.
     */
    fun matchConceptsFromText(tokens: Set<String>): List<Pair<String, Float>> {
        val candidates = mutableMapOf<String, Float>()
        for ((name, node) in NODES) {
            val matched = tokens.intersect(node.triggerKeywords)
            if (matched.isNotEmpty()) {
                var score = (matched.size * 0.20f).coerceAtMost(0.95f)
                // Specificity bonus for specialized child concepts
                if (node.parent != null) {
                    score += 0.25f
                }
                candidates[name] = (candidates[name] ?: 0f) + score
            }
        }
        return candidates.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }
}
