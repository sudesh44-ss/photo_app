package android.net

import android.os.Parcel

/**
 * Lightweight JVM unit-test stub for [Uri], whose constructor is package-private in `android.net`.
 */
class TestUri(private val raw: String) : Uri() {
    override fun isHierarchical(): Boolean = true
    override fun isRelative(): Boolean = false
    override fun getScheme(): String = "content"
    override fun getSchemeSpecificPart(): String = raw
    override fun getEncodedSchemeSpecificPart(): String = raw
    override fun getAuthority(): String = "media"
    override fun getEncodedAuthority(): String = "media"
    override fun getUserInfo(): String? = null
    override fun getEncodedUserInfo(): String? = null
    override fun getHost(): String = "media"
    override fun getPort(): Int = -1
    override fun getPath(): String = raw
    override fun getEncodedPath(): String = raw
    override fun getQuery(): String? = null
    override fun getEncodedQuery(): String? = null
    override fun getFragment(): String? = null
    override fun getEncodedFragment(): String? = null
    override fun getPathSegments(): List<String> = emptyList()
    override fun getLastPathSegment(): String = raw.substringAfterLast('/')
    override fun toString(): String = raw
    override fun buildUpon(): Builder = Builder()
    override fun describeContents(): Int = 0
    override fun writeToParcel(dest: Parcel, flags: Int) {}
}
