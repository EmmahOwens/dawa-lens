package com.dawainnovation.lens.feature.clinical

import android.content.Context
import com.dawainnovation.lens.core.data.model.Medicine
import com.dawainnovation.lens.core.ota.OtaAssetStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class DraAuthorityEntry(
    val authority: String,
    val number: String,
    val website: String?,
    val ambulance: String,
    val ambulanceService: String,
)

data class ResolvedTravelCountry(
    val key: String,
    val displayName: String,
    val lng: Double?,
    val lat: Double?,
    val utcOffsetHours: Double?,
    val timezoneLabel: String?,
    val region: String?,
    val strictCustoms: Boolean,
    val customsSpecifics: String?,
    val dra: DraAuthorityEntry?,
)

private data class DrugBrandHint(
    val id: String,
    val generic: String,
    val usanGeneric: String?,
    val synonyms: List<String>,
    val countryBrands: Map<String, String>,
    val regionalBrands: Map<String, String>,
)

private data class TravelDatabaseSnapshot(
    val dra: Map<String, DraAuthorityEntry>,
    val draSortedKeys: List<String>,
    val draAliases: Map<String, String>,
    val draSortedAliases: List<String>,
    val countries: Map<String, ResolvedTravelCountry>,
    val countrySortedKeys: List<String>,
    val countryAliases: Map<String, String>,
    val countrySortedAliases: List<String>,
    val locationCoords: Map<String, Pair<Double, Double>>,
    val locationSortedKeys: List<String>,
    val usanCountries: Set<String>,
    val brandHints: List<DrugBrandHint>,
)

/**
 * Single-source-of-truth registry loaded from `assets/data/travel_dra_database.json`,
 * generated directly from `src/services/draDatabase.ts`, `src/components/travel/TravelMap.tsx`,
 * and `src/services/offlineTravelService.ts`.
 */
object TravelDraRegistry {

    private const val ASSET_PATH = "data/travel_dra_database.json"

    @Volatile
    private var cachedDb: TravelDatabaseSnapshot? = null
    private val lock = Any()
    private val geocodeCache = ConcurrentHashMap<String, Pair<Double, Double>>()

    fun isLoaded(): Boolean = cachedDb != null

    fun invalidateCache() {
        synchronized(lock) {
            cachedDb = null
        }
    }

    suspend fun preload(context: Context) {
        if (cachedDb != null) return
        withContext(Dispatchers.IO) {
            runCatching { getDb(context) }
        }
    }

    private fun normalizeAlpha(raw: String): String {
        if (raw.isBlank()) return ""
        val nfd = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return nfd
            .replace(Regex("[\\u0300-\\u036f]"), "")
            .lowercase(Locale.US)
            .replace(Regex("[^a-z]"), "")
    }

    private fun getDb(context: Context): TravelDatabaseSnapshot {
        cachedDb?.let { return it }
        synchronized(lock) {
            cachedDb?.let { return it }
            val hadOtaOverride = OtaAssetStore.hasOtaOverride(context, ASSET_PATH)
            val root = runCatching {
                val rawJson = OtaAssetStore.openAsset(context, ASSET_PATH)
                    .bufferedReader()
                    .use { it.readText() }
                JSONObject(rawJson)
            }.recoverCatching { firstErr ->
                if (!hadOtaOverride) throw firstErr
                OtaAssetStore.clearCorruptOverride(context, ASSET_PATH)
                val bundledJson = context.assets.open(ASSET_PATH)
                    .bufferedReader()
                    .use { it.readText() }
                JSONObject(bundledJson)
            }.getOrThrow()

            val draMap = LinkedHashMap<String, DraAuthorityEntry>()
            root.optJSONObject("dra")?.let { draObj ->
                val keys = draObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val o = draObj.optJSONObject(k) ?: continue
                    draMap[k] = DraAuthorityEntry(
                        authority = o.optString("authority"),
                        number = o.optString("number"),
                        website = o.optString("website").takeIf { it.isNotBlank() },
                        ambulance = o.optString("ambulance", "112 / 999"),
                        ambulanceService = o.optString("ambulanceService").ifBlank { "National Emergency & Ambulance Service" },
                    )
                }
            }

            val draAliases = toStringMap(root.optJSONObject("draAliases"))
            val countryAliases = toStringMap(root.optJSONObject("countryAliases"))

            val countriesMap = LinkedHashMap<String, ResolvedTravelCountry>()
            root.optJSONObject("countries")?.let { countriesObj ->
                val keys = countriesObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val o = countriesObj.optJSONObject(k) ?: continue
                    val draEntry = o.optJSONObject("dra")?.let { d ->
                        DraAuthorityEntry(
                            authority = d.optString("authority"),
                            number = d.optString("number"),
                            website = d.optString("website").takeIf { it.isNotBlank() },
                            ambulance = d.optString("ambulance", "112 / 999"),
                            ambulanceService = d.optString("ambulanceService").ifBlank { "National Emergency & Ambulance Service" },
                        )
                    } ?: draMap[k]

                    countriesMap[k] = ResolvedTravelCountry(
                        key = k,
                        displayName = o.optString("displayName").ifBlank {
                            k.replaceFirstChar { it.uppercaseChar() }
                        },
                        lng = if (o.isNull("lng")) null else o.optDouble("lng"),
                        lat = if (o.isNull("lat")) null else o.optDouble("lat"),
                        utcOffsetHours = if (o.isNull("utcOffset")) null else o.optDouble("utcOffset"),
                        timezoneLabel = o.optString("timezoneLabel").takeIf { it.isNotBlank() },
                        region = o.optString("region").takeIf { it.isNotBlank() },
                        strictCustoms = o.optBoolean("strictCustoms", false),
                        customsSpecifics = o.optString("customsSpecifics").takeIf { it.isNotBlank() },
                        dra = draEntry,
                    )
                }
            }

            val coordsMap = LinkedHashMap<String, Pair<Double, Double>>()
            root.optJSONObject("locationCoords")?.let { coordsObj ->
                val keys = coordsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val arr = coordsObj.optJSONArray(k) ?: continue
                    if (arr.length() >= 2) {
                        val lng = arr.optDouble(0, Double.NaN)
                        val lat = arr.optDouble(1, Double.NaN)
                        if (lng.isFinite() && lat.isFinite()) {
                            coordsMap[k] = lng to lat
                        }
                    }
                }
            }

            val usanSet = HashSet<String>()
            root.optJSONArray("usanCountries")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let { usanSet += it }
                }
            }

            val hintsList = ArrayList<DrugBrandHint>()
            root.optJSONObject("brandHints")?.let { hintsObj ->
                val keys = hintsObj.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    val h = hintsObj.optJSONObject(id) ?: continue
                    val synonyms = ArrayList<String>()
                    h.optJSONArray("synonyms")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            arr.optString(i).takeIf { it.isNotBlank() }?.let { synonyms += it.lowercase(Locale.US) }
                        }
                    }
                    hintsList += DrugBrandHint(
                        id = id.lowercase(Locale.US),
                        generic = h.optString("generic"),
                        usanGeneric = h.optString("usanGeneric").takeIf { it.isNotBlank() },
                        synonyms = synonyms,
                        countryBrands = toStringMap(h.optJSONObject("countryBrands")),
                        regionalBrands = toStringMap(h.optJSONObject("regionalBrands")),
                    )
                }
            }

            val parsed = TravelDatabaseSnapshot(
                dra = draMap,
                draSortedKeys = draMap.keys.sortedByDescending { it.length },
                draAliases = draAliases,
                draSortedAliases = draAliases.keys.sortedByDescending { it.length },
                countries = countriesMap,
                countrySortedKeys = countriesMap.keys.sortedByDescending { it.length },
                countryAliases = countryAliases,
                countrySortedAliases = countryAliases.keys.sortedByDescending { it.length },
                locationCoords = coordsMap,
                locationSortedKeys = coordsMap.keys.sortedByDescending { it.length },
                usanCountries = usanSet,
                brandHints = hintsList,
            )
            cachedDb = parsed
            return parsed
        }
    }

    private fun toStringMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optString(k)
            if (v.isNotBlank()) out[k] = v
        }
        return out
    }

    /**
     * Exact port of `lookupDRA()` from `src/services/draDatabase.ts`.
     */
    fun lookupDra(context: Context, destination: String): DraAuthorityEntry? {
        val clean = normalizeAlpha(destination)
        if (clean.isEmpty()) return null
        val db = getDb(context)

        // 1. Direct exact key match
        db.dra[clean]?.let { return it }

        // 2. Direct exact alias match
        db.draAliases[clean]?.let { target ->
            db.dra[target]?.let { return it }
        }

        // 3. Collision-safe alias substring match (longest first, >= 3 chars)
        for (alias in db.draSortedAliases) {
            if (alias.length >= 3 && (clean.contains(alias) || alias.contains(clean))) {
                val target = db.draAliases[alias]
                if (target != null && db.dra[target] != null) return db.dra[target]
            }
        }

        // 4. Collision-safe partial key match (longest first, >= 4 chars)
        for (k in db.draSortedKeys) {
            if (k.length >= 4 && (clean.contains(k) || k.contains(clean))) {
                return db.dra[k]
            }
        }

        return null
    }

    /**
     * Exact port of `normalizeCountryKey()` from `src/services/offlineTravelService.ts`.
     */
    fun normalizeCountryKey(context: Context, destination: String): String {
        val clean = normalizeAlpha(destination)
        if (clean.isEmpty()) return ""
        val db = getDb(context)

        if (db.countries.containsKey(clean)) return clean
        db.countryAliases[clean]?.let { if (db.countries.containsKey(it)) return it }

        for (alias in db.countrySortedAliases) {
            if (alias.length >= 4 && (clean.contains(alias) || alias.contains(clean))) {
                val target = db.countryAliases[alias]
                if (target != null && db.countries.containsKey(target)) return target
            }
        }

        for (k in db.countrySortedKeys) {
            if (k.length >= 4 && (clean.contains(k) || k.contains(clean))) {
                return k
            }
        }

        return clean
    }

    fun resolveCountrySpec(context: Context, destination: String): ResolvedTravelCountry? {
        val db = getDb(context)
        val key = normalizeCountryKey(context, destination)
        if (key.isEmpty()) return null
        return db.countries[key]
    }

    /**
     * Exact port of `resolveDestinationStatic()` from `src/components/travel/TravelMap.tsx`.
     */
    fun resolveCoordinatesStatic(context: Context, destination: String): Pair<Double, Double>? {
        val clean = normalizeAlpha(destination)
        if (clean.isEmpty()) return null
        val db = getDb(context)

        db.locationCoords[clean]?.let { return it }
        db.countryAliases[clean]?.let { target ->
            db.locationCoords[target]?.let { return it }
            db.countries[target]?.let { c ->
                if (c.lng != null && c.lat != null) return c.lng to c.lat
            }
        }
        resolveCountrySpec(context, destination)?.let { c ->
            if (c.lng != null && c.lat != null) return c.lng to c.lat
        }
        for (k in db.locationSortedKeys) {
            if (k.length >= 4 && (clean.contains(k) || k.contains(clean))) {
                return db.locationCoords[k]
            }
        }
        return null
    }

    /**
     * Matches `geocodeFallback()` in `src/components/travel/TravelMap.tsx` using OpenStreetMap Nominatim.
     */
    suspend fun geocodeFallbackOnline(destination: String): Pair<Double, Double>? {
        val cacheKey = destination.trim().lowercase(Locale.US)
        if (cacheKey.length < 3) return null
        geocodeCache[cacheKey]?.let { return it }

        return withContext(Dispatchers.IO) {
            runCatching {
                val q = URLEncoder.encode(destination.trim(), "UTF-8")
                val endpoint = "https://nominatim.openstreetmap.org/search?q=$q&format=json&limit=1&addressdetails=0&email=support@dawa-lens.com"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "DawaLens/2.0.1 Android")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val arr = JSONArray(body)
                        if (arr.length() > 0) {
                            val first = arr.getJSONObject(0)
                            val lng = first.optString("lon").toDoubleOrNull()
                            val lat = first.optString("lat").toDoubleOrNull()
                            if (lng != null && lat != null && lng.isFinite() && lat.isFinite()) {
                                val pair = lng to lat
                                geocodeCache[cacheKey] = pair
                                return@runCatching pair
                            }
                        }
                    }
                    null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
    }

    /**
     * Exact port of `resolveLocalEquivalent()` from `src/services/offlineTravelService.ts`.
     */
    fun resolveLocalEquivalent(
        context: Context,
        med: Medicine,
        countryKey: String,
        region: String?,
    ): String {
        val db = getDb(context)
        val probe = "${med.name} ${med.genericName.orEmpty()}".lowercase(Locale.US)
        val normalizedProbe = normalizeAlpha(probe)
        val usesUsan = countryKey in db.usanCountries || region == "north_america"

        val matchedHint = db.brandHints.firstOrNull { hint ->
            probe.contains(hint.id) ||
                probe.contains(hint.generic.lowercase(Locale.US)) ||
                (hint.usanGeneric != null && probe.contains(hint.usanGeneric.lowercase(Locale.US))) ||
                hint.synonyms.any { syn ->
                    syn.length >= 3 && (probe.contains(syn) || normalizedProbe.contains(normalizeAlpha(syn)))
                }
        }

        if (matchedHint != null) {
            val activeLabel = if (usesUsan && !matchedHint.usanGeneric.isNullOrBlank()) {
                "${matchedHint.usanGeneric} / ${matchedHint.generic}"
            } else {
                matchedHint.generic
            }
            matchedHint.countryBrands[countryKey]?.let { return it }
            if (!region.isNullOrBlank()) {
                matchedHint.regionalBrands[region]?.let { reg ->
                    if (usesUsan && !matchedHint.usanGeneric.isNullOrBlank() &&
                        !reg.contains(matchedHint.usanGeneric, ignoreCase = true)
                    ) {
                        return "$reg (${matchedHint.usanGeneric})"
                    }
                    return reg
                }
            }
            val defBrand = matchedHint.regionalBrands["default"] ?: activeLabel
            if (usesUsan && !matchedHint.usanGeneric.isNullOrBlank() &&
                !defBrand.contains(matchedHint.usanGeneric, ignoreCase = true)
            ) {
                return "$defBrand (${matchedHint.usanGeneric})"
            }
            return defBrand
        }

        val gen = med.genericName?.trim()?.takeIf { it.isNotBlank() && !it.equals(med.name.trim(), ignoreCase = true) }
        return if (gen != null) {
            "$gen (WHO INN Generic — Ask local pharmacist for $gen)"
        } else {
            "${med.name.trim()} (Request WHO INN active ingredient at local pharmacy)"
        }
    }

    fun buildCustomsNotes(
        destinationLabel: String,
        spec: ResolvedTravelCountry?,
        dra: DraAuthorityEntry?,
        medicines: List<Medicine>,
    ): String {
        val combined = medicines.joinToString(" ") { "${it.name} ${it.genericName.orEmpty()}" }.lowercase(Locale.US)
        val hasControlled = Regex(
            "tramadol|codeine|morphine|diazepam|alprazolam|clonazepam|lorazepam|pregabalin|gabapentin|amitriptyline|zolpidem|pseudoephedrine"
        ).containsMatchIn(combined)

        val authorityLabel = dra?.authority ?: "the national drug authority in $destinationLabel"
        val firstLine = if (!spec?.customsSpecifics.isNullOrBlank()) {
            "• **$destinationLabel Entry Rule**: ${spec!!.customsSpecifics}\n"
        } else {
            "• **Regulatory Compliance**: Medications entering **$destinationLabel** are overseen by **$authorityLabel**.\n"
        }
        val controlledLine = if (hasControlled) {
            "• **Controlled / Sedating Medication Alert**: One or more of your medications may be classified as a controlled or restricted substance internationally. Carry a signed, stamped physician's letter stating your diagnosis and daily dosage.\n"
        } else {
            ""
        }
        return firstLine +
            controlledLine +
            "• **Original Packaging**: Keep all tablets and capsules in their original blister packs or pharmacy-labeled bottles matching your passport name.\n" +
            "• **Prescription Copy**: Carry both a printed copy and a digital scan of your doctor's prescription in your hand luggage (avoid packing essential medicines in checked baggage)."
    }

    fun buildHealthRisks(
        destinationLabel: String,
        region: String?,
    ): List<String> = when (region) {
        "east_africa", "west_central_africa" -> listOf(
            "**Vector-Borne Protection (Malaria & Arboviruses)**: High year-round risk in **$destinationLabel**. Sleep under an insecticide-treated net, apply DEET repellent in the evening, and complete any prescribed antimalarial prophylaxis.",
            "**Yellow Fever & Immunization Requirements**: Cross-border travel in the region generally requires a valid **Yellow Fever Vaccination Certificate (Yellow Card)**. Ensure routine tetanus, typhoid, and hepatitis A vaccines are up to date.",
            "**Food, Water & Heat Safety**: Drink only bottled, boiled, or filtered water. Store heat-sensitive medications in a cool, dry pouch away from direct equatorial sunlight.",
        )
        "southern_africa" -> listOf(
            "**Regional Malaria & Tick-Bite Precautions**: Malaria risk is present in low-altitude and northern border areas. Use insect repellent and seek prompt testing if fever develops.",
            "**Water & Food Hygiene**: Tap water is treated in major urban centers, but bottled water is recommended in rural areas. Protect medications from high daytime vehicle temperatures.",
            "**Prescription Continuity**: Carry sufficient stock for your entire trip; foreign prescriptions cannot always be dispensed directly without a local doctor's co-signature.",
        )
        "north_africa", "middle_east" -> listOf(
            "**Extreme Heat & Medication Stability**: High ambient temperatures in **$destinationLabel** can degrade tablets, insulin, and inhalers. Never leave medications in parked vehicles or direct sun; maintain hydration throughout the day.",
            "**Strict Controlled-Substance Inspections**: Airport customs enforce rigorous screening on painkillers, sleeping aids, and sedatives. Keep your doctor's prescription letter accessible at all times.",
            "**Traveler's Diarrhea & Hydration**: Consume sealed bottled water and carry oral rehydration salts (ORS), especially if taking diuretics or blood pressure medications.",
        )
        "south_asia", "east_southeast_asia" -> listOf(
            "**Water & Foodborne Illness Prevention**: Drink only sealed bottled or boiled water in **$destinationLabel** and avoid raw street salads or unpeeled fruit. Dehydration can intensify side effects of blood pressure and diabetes medications.",
            "**Mosquito-Borne Illnesses (Dengue & Malaria)**: Daytime and evening mosquito protection is essential. Avoid NSAIDs (like Ibuprofen or Aspirin) if dengue fever is suspected due to bleeding risk.",
            "**Counterfeit & Brand Verification**: Purchase replacement medicines only from licensed hospital or chain pharmacies, and verify the generic active ingredient (WHO INN) name on the package.",
        )
        "latin_america" -> listOf(
            "**Mosquito & Arbovirus Precautions (Dengue, Zika, Chikungunya)**: Use EPA-approved insect repellent in **$destinationLabel**. Avoid NSAIDs (Ibuprofen, Aspirin, Diclofenac) if acute febrile dengue is suspected; use Paracetamol/Acetaminophen instead.",
            "**Water, Altitude & Food Safety**: Drink bottled or purified water and carry oral rehydration salts. If visiting high-altitude cities, monitor blood pressure and hydration closely.",
            "**Yellow Fever & Pharmacy Access**: A Yellow Fever certificate is required for designated tropical zones. Request medications by their generic active ingredient (WHO INN) at licensed pharmacies.",
        )
        "europe", "north_america", "oceania" -> listOf(
            "**Prescription Refill Restrictions**: Pharmacies in **$destinationLabel** generally cannot dispense prescription-only medicines using a foreign prescription. Pack enough medication for your full stay plus a 7-day buffer for travel delays.",
            "**Climate & Seasonal Adaptation**: Cold weather or dry cabin air can affect respiratory conditions (keep rescue inhalers warm and accessible) and alter hydration needs.",
            "**Travel Insurance & Emergency Documentation**: Medical care for visitors in **$destinationLabel** can be costly. Keep a digital summary of your generic medication names (WHO INN) and allergies on your phone.",
        )
        else -> listOf(
            "**Medication Supply & Storage**: Pack enough medication for your full trip to **$destinationLabel** plus a 7-day reserve in your carry-on bag, stored away from heat and moisture.",
            "**Universal Generic (WHO INN) Identification**: Foreign brand names vary by country — always present the generic active ingredient name to local pharmacists in **$destinationLabel**.",
            "**Emergency Preparedness**: Save the local ambulance and national drug regulatory authority numbers below before departure.",
        )
    }
}
