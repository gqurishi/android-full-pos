package net.orderweb.lite.data.business

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import net.orderweb.lite.data.db.AppDatabase
import net.orderweb.lite.data.db.BusinessProfileEntity
import java.io.File

class BusinessRepository(private val context: Context, db: AppDatabase) {
    private val dao = db.businessDao()

    val profile: Flow<BusinessProfile> = dao.observe().map { it?.toModel() ?: BusinessProfile() }

    val info: Flow<BusinessInfo> = profile.map {
        BusinessInfo(name = it.name.ifBlank { "Your business" }, tillName = TILL_NAME, logoPath = it.logoPath)
    }

    suspend fun save(profile: BusinessProfile) = dao.upsert(profile.toEntity())

    /** Copies a picked image into app storage and returns its path. */
    suspend fun importLogo(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(context.filesDir, "logo-${System.currentTimeMillis()}.img")
            context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
            // Remove older logos so they do not pile up.
            context.filesDir.listFiles { f -> f.name.startsWith("logo-") && f != file }?.forEach { it.delete() }
            file.absolutePath
        }.getOrNull()
    }

    suspend fun seedIfEmpty() {
        if (dao.get() == null) save(BusinessProfile(name = "Urban Bistro"))
    }

    companion object {
        const val TILL_NAME = "Till 1"
    }
}

private fun BusinessProfileEntity.toModel() = BusinessProfile(
    name, phone, email, website, addressLine1, addressLine2, city, postcode, vatNumber, logoPath,
)

private fun BusinessProfile.toEntity() = BusinessProfileEntity(
    name = name.trim(), phone = phone.trim(), email = email.trim(), website = website.trim(),
    addressLine1 = addressLine1.trim(), addressLine2 = addressLine2.trim(), city = city.trim(),
    postcode = postcode.trim().uppercase(), vatNumber = vatNumber.trim().uppercase(), logoPath = logoPath,
)
