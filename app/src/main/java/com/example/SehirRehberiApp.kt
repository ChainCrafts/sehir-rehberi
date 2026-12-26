package com.example

import android.app.Application
import com.example.data.AppRepository
import org.osmdroid.config.Configuration
import java.io.File

/**
 * Uygulama yaşam döngüsünün başlangıç noktası olan özel Application sınıfı.
 * Tüm aktivite ve fragment'lardan önce bir kez çalışarak veri deposunu ve
 * OSMDroid harita önbelleğini güvenli biçimde başlatır.
 */
class SehirRehberiApp : Application() {

    override fun onCreate() {
        super.onCreate()

        // Yerel SharedPreferences önbelleğini, hazır İzmir demo verilerini ve
        // Firebase Auth / Cloud Firestore gerçek zamanlı senkronizasyonunu başlatır.
        AppRepository.init(this)

        // OSMDroid harita karolarının (tile) depolanacağı dizini yalnızca uygulamanın
        // kendi özel cacheDir alanına yönlendirir; böylece harici depolama izni gerekmez.
        val osmConfig = Configuration.getInstance()
        osmConfig.userAgentValue = packageName
        val osmBase = File(cacheDir, "osmdroid")
        val tileCache = File(osmBase, "tiles")
        osmBase.mkdirs()
        tileCache.mkdirs()
        osmConfig.osmdroidBasePath = osmBase
        osmConfig.osmdroidTileCache = tileCache
    }
}
