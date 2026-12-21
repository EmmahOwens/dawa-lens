package com.dawainnovation.lens

/**
 * Pure Kotlin JNI binding class for the shared Rust engine (`libdawa_search.so`).
 *
 * The symbol names in `rust/src/lib.rs` bind to `Java_com_dawainnovation_lens_NativeSearchPlugin_*`,
 * so this class preserves the exact package and symbol signature while containing zero Capacitor
 * or WebView dependencies.
 */
object NativeSearchPlugin {

    val isLibraryLoaded: Boolean by lazy {
        try {
            System.loadLibrary("dawa_search")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    @JvmStatic external fun nativeIsAvailable(): Int
    @JvmStatic external fun nativeFuzzySearch(query: String, limit: Int): String
    @JvmStatic external fun nativeCheckInteractions(drugsJson: String): String
    @JvmStatic external fun nativeEvaluateInteraction(medA: String, medB: String): String
    @JvmStatic external fun nativeIsSameDrugSubstance(medA: String, medB: String): Boolean
    @JvmStatic external fun nativeHaversineDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double
    @JvmStatic external fun nativeComputeAuditHash(prevHash: String, payload: String): String
    @JvmStatic external fun nativeLoadOutlets(datasetId: Int, outletsJson: String): Int
    @JvmStatic external fun nativeQueryOutlets(queryJson: String): String
    @JvmStatic external fun nativeComputeVitality(requestJson: String): String
}
