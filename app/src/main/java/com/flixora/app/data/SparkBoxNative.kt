package com.flixora.app.data

/**
 * Login-free JNI bridge to the Build 836 SparkBoxCore content pipeline.
 * Calls are blocking; callers must invoke them from Dispatchers.IO.
 */
internal object SparkBoxNative {
    init {
        System.loadLibrary("sparkbox_ffi")
        System.loadLibrary("flixora_jni")
    }

    external fun version(): String
    external fun setBlockAdult(blocked: Boolean): String
    external fun home(): String
    external fun suggest(query: String): String
    external fun search(query: String, page: Int, perPage: Int): String
    external fun detailRich(itemJson: String): String
    external fun playDetail(itemJson: String): String
    external fun seasons(subjectId: String): String
    external fun streams(detailJson: String, season: Int, episode: Int, isSeries: Boolean): String
    external fun typeLabel(subjectType: Int): String
    external fun streamKinds(): String
}
